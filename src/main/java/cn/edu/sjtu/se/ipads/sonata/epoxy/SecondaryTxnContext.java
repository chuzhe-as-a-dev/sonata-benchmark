package cn.edu.sjtu.se.ipads.sonata.epoxy;

import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.TxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.epoxy.exception.EpoxySnapshotIsolationAnomalyException;
import cn.edu.sjtu.se.ipads.sonata.epoxy.exception.EpoxyWriteLockUnavailableException;
import cn.edu.sjtu.se.ipads.sonata.exception.UserAbortException;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

import static cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithBranchResult.Result;

@Slf4j
public class SecondaryTxnContext {
    public static final String apiaryID = "__apiaryID__";
    public static final String beginVersion = "__beginVersion__";
    public static final String endVersion = "__endVersion__";

    private static final Map<DbType, Map<String, Map<String, AtomicBoolean>>> LOCK_MANAGER = new ConcurrentHashMap<>();
    private static final Map<DbType, Map<String, Map<String, Set<Long>>>> COMMITTED_WRITES = new ConcurrentHashMap<>();
    private static final Lock VALIDATION_LOCK = new ReentrantLock();

    private final TxnContext txc;
    @Getter
    private final String filterClause;
    @Getter
    private final List<Object> filterParams;

    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;

    private final Map<String, Set<String>> currentLockedKeys = new HashMap<>();  // TODO: remove since we don't retry
    @Getter
    private final Map<String, List<String>> writtenKeys = new HashMap<>();

    public SecondaryTxnContext(JdbcClient jdbcClient, TxnContext txc, PlatformTransactionManager transactionManager) {
        this.txc = txc;
        this.filterClause = buildFilterClause();
        this.filterParams = buildFilterParams();
        this.jdbcClient = jdbcClient;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public static void gc(DbType dbType, Set<TxnContext> activeTransactions, JdbcClient jdbcClient) {
        long globalxmin = activeTransactions.stream().mapToLong(TxnContext::xmin).min().getAsLong();
        // No need to keep track of writes that are visible to all active or future transactions.
        COMMITTED_WRITES.getOrDefault(dbType, Collections.emptyMap())
                .values()
                .forEach(i -> i.values().forEach(w -> w.removeIf(txID -> txID < globalxmin)));
        // Delete old versions that are no longer visible to any active or future transaction.
        // Retry until success.
        for (String tableName : LOCK_MANAGER.getOrDefault(dbType, Collections.emptyMap()).keySet()) {
            var query = String.format("delete from %s where %s < ?", tableName, endVersion);
            while (true) {
                try {
                    jdbcClient.sql(query).param(globalxmin).update();
                    break;
                } catch (PessimisticLockingFailureException ignored) {
                }
            }
        }
    }

    public <T> WithBranchResult<T> doBranch(Callable<T> callable) {
        while (true) {
            try {
                return transactionTemplate.execute(status -> {
                    try {
                        var result = callable.call();
                        return new Result(true, getWrittenKeys()).wrap(result);
                    } catch (EpoxyWriteLockUnavailableException | EpoxySnapshotIsolationAnomalyException |
                             UserAbortException e) {
                        return new Result(false, getWrittenKeys()).wrap(null);
                    } catch (PessimisticLockingFailureException e) {
                        throw e;  // let outer loop retry
                    } catch (Throwable e) {
                        log.warn("Unexpected exception during epoxy branch: {}", e.getMessage(), e);
                        throw new RuntimeException(e);
                    }
                });
            } catch (PessimisticLockingFailureException ignored) {
            }
        }
    }

    private String buildFilterClause() {
        // TODO: This implementation assume predicates at the end. No more group by or others. May find a better solution.
        // Also hard to use prepared statement because the number of active transactions varies.
        StringBuilder filterQuery = new StringBuilder();
        String activeTxnString = txc.activeTransactions().stream().map(v -> "?").collect(Collectors.joining(", "));

        // Add filters to the end.
        // Query would be <user query> AND ((beginVersion < txc.xmax? AND beginVersion NOT IN (?, ?..)) OR beginVersion = txID?) AND (endVersion > xmax? OR endVersion IN (?, ?) ) AND endVersion != txID?.
        // Number of prepared parameters: input + xmax + numActiveTxn + txid + xmax + numActiveTxn + txid.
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

    private List<Object> buildFilterParams() {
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
        apiaryInput[inputIdx] = txc.txID();

        return Arrays.stream(apiaryInput).toList();
    }

    public int upsert(DbType dbType, String tableName, String id, Object... input) {

        // Grab write lock for the upsert.
        // Remember which locks are grabbed because we do not want to re-grab the lock during local retries.
        LOCK_MANAGER.putIfAbsent(dbType, new ConcurrentHashMap<>());
        LOCK_MANAGER.get(dbType).putIfAbsent(tableName, new ConcurrentHashMap<>());
        LOCK_MANAGER.get(dbType).get(tableName).putIfAbsent(id, new AtomicBoolean(false));
        boolean available = LOCK_MANAGER.get(dbType).get(tableName).get(id).compareAndSet(false, true);
        if (!available) {
            throw new EpoxyWriteLockUnavailableException("MySQL tuple locked");
        } else {
            currentLockedKeys.putIfAbsent(tableName, new HashSet<>());
            currentLockedKeys.get(tableName).add(id);
        }

        // TODO: This interface is not the natural SQL interface. Figure out a better one? E.g., can we support arbitrary update queries?
        String insert = "insert into %s values (?, ?, ?".formatted(tableName) + ", ?".repeat(input.length) + ");";

        writtenKeys.putIfAbsent(tableName, new ArrayList<>());
        writtenKeys.get(tableName).add(id);
        Object[] apiaryInput = new Object[input.length + 3];
        apiaryInput[0] = id;
        apiaryInput[1] = txc.txID();
        apiaryInput[2] = Long.MAX_VALUE;
        System.arraycopy(input, 0, apiaryInput, 3, input.length);

        int result = jdbcClient.sql(insert).params(Arrays.stream(apiaryInput).toList()).update();
        if (result != 1) {
            throw new RuntimeException(
                    "Inserting new version to table %s (id: %s) affected %d row(s)".formatted(tableName, id, result));
        }

        // make writes visible
        // UPDATE table SET __endVersion__ = ? WHERE __apiaryID__ = ? and __beginVersion__ < ? and __endVersion__ == infinity
        String update = "update " + tableName + " set " + SecondaryTxnContext.endVersion + " = ? where " +
                        SecondaryTxnContext.apiaryID + " = ? and " + SecondaryTxnContext.beginVersion + " < ? and " +
                        SecondaryTxnContext.endVersion + " = ?";
        result = jdbcClient.sql(update).param(txc.txID()).param(id).param(txc.txID()).param(Long.MAX_VALUE).update();
        if (result > 1) {
            throw new RuntimeException(
                    "Visibility update to table %s (id: %s) affected %d row(s)".formatted(tableName, id, result));
        }

        return result;
    }

    public int delete(DbType dbType, String tableName, String id) {

        // Grab write lock for the upsert.
        // Remember which locks are grabbed because we do not want to re-grab the lock during local retries.
        LOCK_MANAGER.putIfAbsent(dbType, new ConcurrentHashMap<>());
        LOCK_MANAGER.get(dbType).putIfAbsent(tableName, new ConcurrentHashMap<>());
        LOCK_MANAGER.get(dbType).get(tableName).putIfAbsent(id, new AtomicBoolean(false));
        boolean available = LOCK_MANAGER.get(dbType).get(tableName).get(id).compareAndSet(false, true);
        if (!available) {
            throw new EpoxyWriteLockUnavailableException("MySQL tuple locked");
        } else {
            currentLockedKeys.putIfAbsent(tableName, new HashSet<>());
            currentLockedKeys.get(tableName).add(id);
        }

        writtenKeys.putIfAbsent(tableName, new ArrayList<>());
        writtenKeys.get(tableName).add(id);

        // make writes visible
        // UPDATE table SET __endVersion__ = ? WHERE __apiaryID__ = ? and __beginVersion__ < ? and __endVersion__ == infinity
        String update = "update " + tableName + " set " + SecondaryTxnContext.endVersion + " = ? where " +
                        SecondaryTxnContext.apiaryID + " = ? and " + SecondaryTxnContext.beginVersion + " < ? and " +
                        SecondaryTxnContext.endVersion + " = ?";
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

        return result;
    }

    public boolean validate(DbType dbType, Map<String, List<String>> writtenKeys) {
        Set<Long> activeTransactions = new HashSet<>(txc.activeTransactions());

        VALIDATION_LOCK.lock();

        boolean valid = true;
        for (String table : writtenKeys.keySet()) {
            for (String key : writtenKeys.get(table)) {
                // Has the key been modified by a transaction not in the snapshot?
                Set<Long> writes = COMMITTED_WRITES.getOrDefault(dbType, Collections.emptyMap())
                        .getOrDefault(table, Collections.emptyMap())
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
            for (String table : writtenKeys.keySet()) {
                for (String key : writtenKeys.get(table)) {
                    COMMITTED_WRITES.putIfAbsent(dbType, new ConcurrentHashMap<>());
                    COMMITTED_WRITES.get(dbType).putIfAbsent(table, new ConcurrentHashMap<>());
                    COMMITTED_WRITES.get(dbType).get(table).putIfAbsent(key, ConcurrentHashMap.newKeySet());
                    COMMITTED_WRITES.get(dbType).get(table).get(key).add(txc.txID());
                }
            }
        }

        VALIDATION_LOCK.unlock();

        return valid;
    }

    public void commit(DbType dbType, Map<String, List<String>> writtenKeys) {
        for (String table : writtenKeys.keySet()) {
            for (String key : writtenKeys.get(table)) {
                var ok = LOCK_MANAGER.get(dbType).get(table).get(key).compareAndSet(true, false);
                if (!ok) {
                    throw new RuntimeException("Key %s:%s is already unlocked when commit".formatted(table, key));
                }
            }
        }
    }

    public void rollback(DbType dbType, Map<String, List<String>> writtenKeys) {
        while (true) {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    // Seems that we need to remove the txn ID from COMMITTED_WRITES, but the original implementation does not. It's
                    // not a correctness issue but might rather cause future false validation failures.

                    for (String table : writtenKeys.keySet()) {
                        jdbcClient.sql("delete from " + table + " where " + beginVersion + " = ?")
                                .param(txc.txID())
                                .update();

                        jdbcClient.sql("update " + table + " set " + endVersion + " = ? where " + endVersion + " = ?")
                                .param(Long.MAX_VALUE)
                                .param(txc.txID())
                                .update();

                        for (String key : writtenKeys.get(table)) {
                            var ok = LOCK_MANAGER.get(dbType).get(table).get(key).compareAndSet(true, false);
                            if (!ok) {
                                throw new RuntimeException(
                                        "Key %s:%s is already unlocked when commit".formatted(table, key));
                            }
                        }
                    }
                });
                break;
            } catch (PessimisticLockingFailureException ignored) {
            }
        }
    }

//    public static void repeatUntilSuccess(Runnable runnable) {
//        while (true) {
//            try {
//                runnable.run();
//                break;
//            } catch (PessimisticLockingFailureException ignored) {
//            }
//        }
//    }

//    public static <T> T repeatUntilSuccess(Callable<T> callable) throws Exception {
//        while (true) {
//            try {
//                return callable.call();
//            } catch (PessimisticLockingFailureException ignored) {
//            }
//        }
//    }
}
