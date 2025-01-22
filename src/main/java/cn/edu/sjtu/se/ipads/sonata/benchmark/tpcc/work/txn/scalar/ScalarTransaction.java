package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.scalar;

import com.scalar.db.api.TwoPhaseCommitTransaction;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.TpccRecord.NAMESPACE;

abstract public class ScalarTransaction {

    static protected final boolean useTableIndex = false;  // ScalarDB's default
    static protected final boolean isNpOnly = false;  // new order & payment only

    protected final TwoPhaseCommitTransactionManager manager;

    public ScalarTransaction(TwoPhaseCommitTransactionManager manager) {
        this.manager = manager;
    }

    protected TwoPhaseCommitTransaction joinTransaction(String txnId) throws TransactionException {
        TwoPhaseCommitTransaction transaction = manager.join(txnId);
        transaction.withNamespace(NAMESPACE);
        return transaction;
    }
}
