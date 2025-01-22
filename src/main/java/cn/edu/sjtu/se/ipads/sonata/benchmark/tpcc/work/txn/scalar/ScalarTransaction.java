package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.scalar;

import com.scalar.db.api.DistributedTransaction;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.TwoPhaseCommitTransaction;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.TpccRecord.NAMESPACE;

abstract public class ScalarTransaction {

    static protected final boolean useTableIndex = false;  // ScalarDB's default
    static protected final boolean isNpOnly = false;  // new order & payment only

    protected final DistributedTransactionManager distributedTransactionManager;
    protected final TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager;

    public ScalarTransaction(DistributedTransactionManager distributedTransactionManager,
            TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager) {
        this.distributedTransactionManager = distributedTransactionManager;
        this.twoPhaseCommitTransactionManager = twoPhaseCommitTransactionManager;
    }

    protected DistributedTransaction beginLocal() throws TransactionException {
        DistributedTransaction transaction = distributedTransactionManager.begin();
        transaction.withNamespace(NAMESPACE);
        return transaction;
    }

    protected TwoPhaseCommitTransaction joinTransaction(String txnId) throws TransactionException {
        TwoPhaseCommitTransaction transaction = twoPhaseCommitTransactionManager.join(txnId);
        transaction.withNamespace(NAMESPACE);
        return transaction;
    }
}
