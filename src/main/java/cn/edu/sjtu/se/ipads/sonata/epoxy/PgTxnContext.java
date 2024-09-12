package cn.edu.sjtu.se.ipads.sonata.epoxy;

import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import lombok.Getter;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Consumer;
import java.util.function.Function;

public class PgTxnContext {

    public record TxnContext(long txID, long xmin, long xmax, List<Long> activeTransactions,
                             AtomicInteger querySeqNum) {
    }

    private static final ReadWriteLock ACTIVE_TRANSACTIONS_LOCK = new ReentrantReadWriteLock();
    private static final Set<TxnContext> ACTIVE_TRANSACTIONS = ConcurrentHashMap.newKeySet();
    private static final Set<TxnContext> ABORTED_TRANSACTIONS = ConcurrentHashMap.newKeySet();

    private static long biggestxmin = Long.MIN_VALUE;
    private static TxnContext latestTransactionContext;

    @Getter
    private final TxnContext txc;
    @Getter
    private final Map<String, List<Map<String, List<String>>>> secondaryWrittenKeys = new HashMap<>();

    public PgTxnContext(JdbcClient jdbcClient) {
        ACTIVE_TRANSACTIONS_LOCK.readLock().lock();

        long txID = jdbcClient.sql("select txid_current()").query(Long.class).single();
        var snapshotStr = jdbcClient.sql("select pg_current_snapshot()").query(String.class).single();
        long xmin = PgUtil.parseXmin(snapshotStr);
        long xmax = PgUtil.parseXmax(snapshotStr);
        List<Long> activeTxIDs = PgUtil.parseActiveTransactions(snapshotStr);
        activeTxIDs.addAll(ABORTED_TRANSACTIONS.stream().map(t -> t.txID).filter(t -> t < xmax).toList());
        for (TxnContext t : ACTIVE_TRANSACTIONS) {
            if (t.txID < xmax && !activeTxIDs.contains(t.txID)) {
                var status = jdbcClient.sql("select txid_status(" + t.txID + ")").query(String.class).single();
                if (status.equals("aborted")) {
                    activeTxIDs.add(t.txID);
                }
            }
        }
        this.txc = new TxnContext(txID, xmin, xmax, activeTxIDs, new AtomicInteger(0));

        ACTIVE_TRANSACTIONS.add(txc);
        latestTransactionContext = txc;
        if (txc.xmin > biggestxmin) {
            biggestxmin = txc.xmin;
        }

        ACTIVE_TRANSACTIONS_LOCK.readLock().unlock();
    }

    public void addWrittenKeys(String dbType, Map<String, List<String>> keys) {
        // Since there can be multiple branches of the same db type, we don't merge them so that separate validation
        // commands can be sent.

        secondaryWrittenKeys.putIfAbsent(dbType, new ArrayList<>());
        secondaryWrittenKeys.get(dbType).add(keys);
    }

    public void validate(Function<WithTxnContext<Map<String, List<String>>>, Boolean> mysqlValidator,
                         Function<WithTxnContext<Map<String, List<String>>>, Boolean> pgValidator) {
        boolean valid = true;
        for (String secondary : secondaryWrittenKeys.keySet()) {
            var maps = secondaryWrittenKeys.get(secondary);
            for (var map : maps) {
                if (secondary.equals("pg")) {
                    valid &= pgValidator.apply(new WithTxnContext<>(txc, map));
                } else {
                    valid &= mysqlValidator.apply(new WithTxnContext<>(txc, map));
                }
            }
        }

        if (!valid) {
            throw new GlobalTransactionAbort();
        }
    }

    public void commit(Consumer<WithTxnContext<Map<String, List<String>>>> mysqlCommitter,
                       Consumer<WithTxnContext<Map<String, List<String>>>> pgCommitter) {
        for (String secondary : secondaryWrittenKeys.keySet()) {
            var maps = secondaryWrittenKeys.get(secondary);
            for (var map : maps) {
                if (secondary.equals("pg")) {
                    pgCommitter.accept(new WithTxnContext<>(txc, map));
                } else {
                    mysqlCommitter.accept(new WithTxnContext<>(txc, map));
                }
            }
        }

        ACTIVE_TRANSACTIONS.remove(txc);
    }

    public void rollback(Consumer<WithTxnContext<Map<String, List<String>>>> mysqlAborter,
                       Consumer<WithTxnContext<Map<String, List<String>>>> pgAborter) {
        ABORTED_TRANSACTIONS.add(txc);

        for (String secondary : secondaryWrittenKeys.keySet()) {
            var maps = secondaryWrittenKeys.get(secondary);
            for (var map : maps) {
                if (secondary.equals("pg")) {
                    pgAborter.accept(new WithTxnContext<>(txc, map));
                } else {
                    mysqlAborter.accept(new WithTxnContext<>(txc, map));
                }
            }
        }

        ABORTED_TRANSACTIONS.remove(txc);
        ACTIVE_TRANSACTIONS.remove(txc);
    }
}
