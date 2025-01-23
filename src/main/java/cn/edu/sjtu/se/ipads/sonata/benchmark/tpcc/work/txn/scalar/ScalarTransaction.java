package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.scalar;

import com.scalar.db.api.TwoPhaseCommitTransaction;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.TpccRecord.NAMESPACE;

abstract public class ScalarTransaction {

    static protected final boolean useTableIndex = false;  // ScalarDB's default
    static protected final boolean isNpOnly = false;  // new order & payment only

    protected final TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager;

    public ScalarTransaction(TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager) {
        this.twoPhaseCommitTransactionManager = twoPhaseCommitTransactionManager;
    }

    protected boolean runLocally(TransactionalWork work) throws TransactionException {
        TwoPhaseCommitTransaction transaction = beginTransaction();
        try {
            work.doWork(transaction);
            transaction.prepare();
            transaction.validate();
            transaction.commit();
            return true;
        } catch (TransactionException e) {
            transaction.rollback();
            return false;
        }
    }

    protected TwoPhaseCommitTransaction beginTransaction() throws TransactionException {
        TwoPhaseCommitTransaction transaction = twoPhaseCommitTransactionManager.begin();
        transaction.withNamespace(NAMESPACE);
        return transaction;
    }

    protected TwoPhaseCommitTransaction joinTransaction(String txnId) throws TransactionException {
        TwoPhaseCommitTransaction transaction = twoPhaseCommitTransactionManager.join(txnId);
        transaction.withNamespace(NAMESPACE);
        return transaction;
    }

    public interface TransactionalWork {
        void doWork(TwoPhaseCommitTransaction transaction) throws TransactionException;
    }
}
