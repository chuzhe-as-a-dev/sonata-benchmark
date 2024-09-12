package cn.edu.sjtu.se.ipads.sonata.epoxy;

import cn.edu.sjtu.se.ipads.sonata.exception.EpoxyWriteLockUnavailableException;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

@Slf4j
public class MysqlTxnContext {
    public static final String apiaryID = "__apiaryID__";
    public static final String beginVersion = "__beginVersion__";
    public static final String endVersion = "__endVersion__";

    private static final Map<String, Map<String, AtomicBoolean>> LOCK_MANAGER = new ConcurrentHashMap<>();
    private static final Lock VALIDATION_LOCK = new ReentrantLock();
    private static final Map<String, Map<String, Set<Long>>> COMMITTED_WRITES = new ConcurrentHashMap<>();

    private final PgTxnContext.TxnContext txc;
    private final Map<String, Set<String>> currentLockedKeys = new HashMap<>();
    @Getter
    private final Map<String, List<String>> writtenKeys = new HashMap<>();
    private final JdbcClient jdbcClient;

    public MysqlTxnContext(JdbcClient jdbcClient, PgTxnContext.TxnContext txc) {
        this.txc = txc;
        this.jdbcClient = jdbcClient;
    }

    public String epoxyFilter() {
        // TODO: This implementation assume predicates at the end. No more group by or others. May find a better solution.
        // Also hard to use prepared statement because the number of active transactions varies.
        StringBuilder filterQuery = new StringBuilder();
        String activeTxnString = txc.activeTransactions().stream().map(v -> "?").collect(Collectors.joining(", "));

        // Add filters to the end.
        // Query would be <user query> AND ((beginVersion < txc.xmax? AND beginVersion NOT IN (?, ?..)) OR beginVersion = txID?) AND (endVersion > xmax? OR endVersion IN (?, ?) ) AND endVersion != txID?.
        // Number of prepared parameters: input + xmax + numActiveTxn + txid + xmax + numActiveTxn + txid.
        int numParams = 4 + (2 * txc.activeTransactions().size());

        filterQuery.append(String.format(" AND (( %s < ? ", beginVersion));
        if (!activeTxnString.isEmpty()) {
            filterQuery.append(String.format(" AND %s NOT IN ( %s ))", beginVersion, activeTxnString));
        } else {
            filterQuery.append(" )");
        }
        // It needs to read its own writes.
        filterQuery.append(String.format(" OR %s = ?)", beginVersion));

        filterQuery.append(String.format(" AND ( %s >= ? ", endVersion));
        if (!activeTxnString.isEmpty()) {
            filterQuery.append(String.format(" OR %s IN ( %s ))", endVersion, activeTxnString));

        } else {
            filterQuery.append(" )");
        }

        // It needs to read its own writes.
        filterQuery.append(String.format(" AND %s != ? ", endVersion));

        return filterQuery.toString();
    }

    public List<Object> epoxyParams() {
        int inputIdx = 0;
        int numParams = 4 + (2 * txc.activeTransactions().size());
        Object[] apiaryInput = new Object[numParams];
        apiaryInput[inputIdx++] = txc.xmax();
        for (int i = 0; i < txc.activeTransactions().size(); i++) {
            apiaryInput[inputIdx++] = txc.activeTransactions().get(i);
        }
        apiaryInput[inputIdx++] = txc.txID();
        apiaryInput[inputIdx++] = txc.xmax();
        for (int i = 0; i < txc.activeTransactions().size(); i++) {
            apiaryInput[inputIdx++] = txc.activeTransactions().get(i);
        }
        apiaryInput[inputIdx++] = txc.txID();

        return Arrays.stream(apiaryInput).toList();
    }

    public void upsert(String tableName, String id, Object... input) {

        // Grab write lock for the upsert.
        // Remember which locks are grabbed because we do not want to re-grab the lock during local retries.
        LOCK_MANAGER.putIfAbsent(tableName, new ConcurrentHashMap<>());
        LOCK_MANAGER.get(tableName).putIfAbsent(id, new AtomicBoolean(false));
        boolean available = LOCK_MANAGER.get(tableName).get(id).compareAndSet(false, true);
        if (!available) {
            throw new EpoxyWriteLockUnavailableException("MySQL tuple locked");
        } else {
            currentLockedKeys.putIfAbsent(tableName, new HashSet<>());
            currentLockedKeys.get(tableName).add(id);
        }

        // TODO: This interface is not the natural SQL interface. Figure out a better one? E.g., can we support arbitrary update queries?
        String insert = "insert into %s values (?, ?, ?" + ", ?".repeat(input.length) + ");";
        insert = String.format(insert, tableName);

        writtenKeys.putIfAbsent(tableName, new ArrayList<>());
        writtenKeys.get(tableName).add(id);
        Object[] apiaryInput = new Object[input.length + 3];
        apiaryInput[0] = id;
        apiaryInput[1] = txc.txID();
        apiaryInput[2] = Long.MAX_VALUE;
        System.arraycopy(input, 0, apiaryInput, 3, input.length);
        jdbcClient.sql(insert).params(Arrays.stream(apiaryInput).toList()).update();

        // make writes visible
        // UPDATE table SET __endVersion__ = ? WHERE __apiaryID__ = ? and __beginVersion__ < ? and __endVersion__ == infinity
        String update = "update " + tableName + " set " + MysqlTxnContext.endVersion + " = ? where " +
                        MysqlTxnContext.apiaryID + " = ? and " + MysqlTxnContext.beginVersion + " < ? and " +
                        MysqlTxnContext.endVersion + " = ?";
        int result = jdbcClient.sql(update)
                .param(txc.txID())
                .param(id)
                .param(txc.txID())
                .param(Long.MAX_VALUE)
                .update();
        if (result > 1) {
            throw new RuntimeException(
                    "Visibility update to table %s (id: %s) affected %d row(s)".formatted(tableName, id, result));
        }
    }

    public boolean validate(Map<String, List<String>> writtenKeys) {
        Set<Long> activeTransactions = new HashSet<>(txc.activeTransactions());

        VALIDATION_LOCK.lock();

        boolean valid = true;
        for (String table : writtenKeys.keySet()) {
            for (String key : writtenKeys.get(table)) {
                // Has the key been modified by a transaction not in the snapshot?
                Set<Long> writes = COMMITTED_WRITES.getOrDefault(table, Collections.emptyMap())
                        .getOrDefault(key, Collections.emptySet());
                for (Long write : writes) {
                    if (write >= txc.xmax() || activeTransactions.contains(write)) {
                        valid = false;
                        break;
                    }
                }
            }
        }
        if (valid) {
            for (String collection : writtenKeys.keySet()) {
                for (String key : writtenKeys.get(collection)) {
                    COMMITTED_WRITES.putIfAbsent(collection, new ConcurrentHashMap<>());
                    COMMITTED_WRITES.get(collection).putIfAbsent(key, ConcurrentHashMap.newKeySet());
                    COMMITTED_WRITES.get(collection).get(key).add(txc.txID());
                }
            }
        }

        VALIDATION_LOCK.unlock();

        return valid;
    }

    public void commit(Map<String, List<String>> writtenKeys) {
        for (String table : writtenKeys.keySet()) {
            for (String key : writtenKeys.get(table)) {
                var ok = LOCK_MANAGER.get(table).get(key).compareAndSet(true, false);
                if (!ok) {
                    throw new RuntimeException("Key %s:%s is already unlocked when commit".formatted(table, key));
                }
            }
        }
    }

    public void rollback(Map<String, List<String>> writtenKeys) {
        for (String table : writtenKeys.keySet()) {
            jdbcClient.sql("delete from " + table + " where " + beginVersion + " = ?").param(txc.txID()).update();
            jdbcClient.sql("update " + table + " set " + endVersion + " = ? where " + endVersion + " = ?")
                    .param(Long.MAX_VALUE)
                    .param(txc.txID())
                    .update();
            for (String key : writtenKeys.get(table)) {
                var ok = LOCK_MANAGER.get(table).get(key).compareAndSet(true, false);
                if (!ok) {
                    throw new RuntimeException("Key %s:%s is already unlocked when commit".formatted(table, key));
                }
            }
        }
    }
}
