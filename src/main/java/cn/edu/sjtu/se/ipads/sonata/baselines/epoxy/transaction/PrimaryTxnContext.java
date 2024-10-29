package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.DbType;
import lombok.Getter;
import lombok.ToString;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Consumer;
import java.util.function.Function;

@ToString
public class PrimaryTxnContext {

    private static final ReadWriteLock ACTIVE_TRANSACTIONS_LOCK = new ReentrantReadWriteLock();
    private static final Set<WithTxnContext.TxnContext> ACTIVE_TRANSACTIONS = ConcurrentHashMap.newKeySet();
    private static final Set<WithTxnContext.TxnContext> ABORTED_TRANSACTIONS = ConcurrentHashMap.newKeySet();
    @SuppressWarnings("WriteOnlyObject")
    @Getter
    private static final AtomicReference<WithTxnContext.TxnContext> latestTransactionContext = new AtomicReference<>();
    private static long biggestxmin = Long.MIN_VALUE;
    @Getter
    private final WithTxnContext.TxnContext txc;
    private final Map<DbType, List<Map<String, List<String>>>> secondaryWrittenKeys = new HashMap<>(); // note: never GC-ed

    public PrimaryTxnContext(JdbcClient jdbcClient) {
        ACTIVE_TRANSACTIONS_LOCK.readLock().lock();

        long txID = jdbcClient.sql("select txid_current()").query(Long.class).single();
        var snapshotStr = jdbcClient.sql("select pg_current_snapshot()").query(String.class).single();
        long xmin = PgUtil.parseXmin(snapshotStr);
        long xmax = PgUtil.parseXmax(snapshotStr);
        List<Long> activeTxIDs = PgUtil.parseActiveTransactions(snapshotStr);
        activeTxIDs.addAll(
                ABORTED_TRANSACTIONS.stream().map(WithTxnContext.TxnContext::txID).filter(t -> t < xmax).toList());
        for (WithTxnContext.TxnContext t : ACTIVE_TRANSACTIONS) {
            if (t.txID() < xmax && !activeTxIDs.contains(t.txID())) {
                var status = jdbcClient.sql("select txid_status(" + t.txID() + ")").query(String.class).single();
                if (status.equals("aborted")) {
                    activeTxIDs.add(t.txID());
                }
            }
        }
        this.txc = new WithTxnContext.TxnContext(txID, xmin, xmax, activeTxIDs, new AtomicInteger(0));

        ACTIVE_TRANSACTIONS.add(txc);
        latestTransactionContext.set(txc);
        if (txc.xmin() > biggestxmin) {
            biggestxmin = txc.xmin();
        }

        ACTIVE_TRANSACTIONS_LOCK.readLock().unlock();
    }

    public static Set<WithTxnContext.TxnContext> getActiveTransactions() {
        ACTIVE_TRANSACTIONS_LOCK.writeLock().lock();
        var txSnapshot = new HashSet<>(ACTIVE_TRANSACTIONS);
        if (txSnapshot.isEmpty()) {
            txSnapshot.add(new WithTxnContext.TxnContext(0, biggestxmin, biggestxmin, new ArrayList<>(),
                    new AtomicInteger(0)));
        }
        ACTIVE_TRANSACTIONS_LOCK.writeLock().unlock();
        return txSnapshot;
    }

    public <T> WithTxnContext<T> wrap(T toWrap) {
        return txc.wrap(toWrap);
    }

    public void addWrittenKeys(DbType dbType, Map<String, List<String>> writtenKeys) {
        // We don't merge maps, as it is derived from the assumption that there is only a single DB instance for each DB
        // type. In general, there can be many, and we need to send individual, different validate/commit/rollback
        // requests.

        secondaryWrittenKeys.putIfAbsent(dbType, new ArrayList<>());
        secondaryWrittenKeys.get(dbType).add(writtenKeys);
    }

    public void commitSecondaries(RestClient mysqlRestClient, RestClient pgRestClient) {
        commitSecondaries((keysWithCtx) -> mysqlRestClient.post()
                .uri("/epoxy/mysql/commit")
                .body(keysWithCtx)
                .retrieve()
                .toBodilessEntity(), (keysWithCtx) -> pgRestClient.post()
                .uri("/epoxy/pg/commit")
                .body(keysWithCtx)
                .retrieve()
                .toBodilessEntity());
    }

    public boolean validateSecondaries(RestClient mysqlRestClient, RestClient pgRestClient) {
        return validateSecondaries((keysWithCtx) -> mysqlRestClient.post()
                .uri("/epoxy/mysql/validate")
                .body(keysWithCtx)
                .retrieve()
                .body(Boolean.class), (keysWithCtx) -> pgRestClient.post()
                .uri("/epoxy/pg/validate")
                .body(keysWithCtx)
                .retrieve()
                .body(Boolean.class));
    }

    public void rollbackSecondaries(RestClient mysqlRestClient, RestClient pgRestClient) {
        rollbackSecondaries((keysWithCtx) -> mysqlRestClient.post()
                .uri("/epoxy/mysql/rollback")
                .body(keysWithCtx)
                .retrieve()
                .toBodilessEntity(), (keysWithCtx) -> pgRestClient.post()
                .uri("/epoxy/pg/rollback")
                .body(keysWithCtx)
                .retrieve()
                .toBodilessEntity());
    }

    private boolean validateSecondaries(Function<WithTxnContext<Map<String, List<String>>>, Boolean> mysqlValidator,
            Function<WithTxnContext<Map<String, List<String>>>, Boolean> pgValidator) {
        boolean valid = true;

        for (DbType dbType : secondaryWrittenKeys.keySet()) {
            var maps = secondaryWrittenKeys.get(dbType);
            for (var map : maps) {
                if (dbType == DbType.PG) {
                    valid &= pgValidator.apply(wrap(map));
                } else {
                    valid &= mysqlValidator.apply(wrap(map));
                }
            }
        }

        return valid;
    }

    private void commitSecondaries(Consumer<WithTxnContext<Map<String, List<String>>>> mysqlCommitter,
            Consumer<WithTxnContext<Map<String, List<String>>>> pgCommitter) {
        for (DbType dbType : secondaryWrittenKeys.keySet()) {
            var maps = secondaryWrittenKeys.get(dbType);
            for (var map : maps) {
                if (dbType == DbType.PG) {
                    pgCommitter.accept(wrap(map));
                } else {
                    mysqlCommitter.accept(wrap(map));
                }
            }
        }

        ACTIVE_TRANSACTIONS.remove(txc);
    }

    private void rollbackSecondaries(Consumer<WithTxnContext<Map<String, List<String>>>> mysqlAborter,
            Consumer<WithTxnContext<Map<String, List<String>>>> pgAborter) {
        ABORTED_TRANSACTIONS.add(txc);

        for (DbType dbType : secondaryWrittenKeys.keySet()) {
            var maps = secondaryWrittenKeys.get(dbType);
            for (var map : maps) {
                if (dbType == DbType.PG) {
                    pgAborter.accept(wrap(map));
                } else {
                    mysqlAborter.accept(wrap(map));
                }
            }
        }

        ABORTED_TRANSACTIONS.remove(txc);
        ACTIVE_TRANSACTIONS.remove(txc);
    }

}
