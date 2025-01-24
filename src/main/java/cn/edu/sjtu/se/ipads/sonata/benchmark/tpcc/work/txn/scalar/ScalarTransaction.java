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

    protected final TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager;
    protected final DistributedTransactionManager distributedTransactionManager;

    public ScalarTransaction(TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager,
            DistributedTransactionManager distributedTransactionManager) {
        this.twoPhaseCommitTransactionManager = twoPhaseCommitTransactionManager;
        this.distributedTransactionManager = distributedTransactionManager;
    }

    protected boolean runLocally(TransactionalWork work) throws TransactionException {
        DistributedTransaction transaction = distributedTransactionManager.begin();
        transaction.withNamespace(NAMESPACE);
        try {
            work.doWork(transaction);
            transaction.commit();
            return true;
        } catch (TransactionException e) {
            transaction.rollback();
            return false;
        }
    }

    protected TwoPhaseCommitTransaction joinTransaction(String txnId) throws TransactionException {
        TwoPhaseCommitTransaction transaction = twoPhaseCommitTransactionManager.join(txnId);
        transaction.withNamespace(NAMESPACE);
        return transaction;
    }

    public interface TransactionalWork {
        void doWork(DistributedTransaction transaction) throws TransactionException;
    }
}
