package cn.edu.sjtu.se.ipads.sonata.baselines.scalar;

import com.scalar.db.api.TwoPhaseCommitTransaction;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionNotFoundException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

public class ScalarService {

    protected final TwoPhaseCommitTransactionManager manager;

    ScalarService(TwoPhaseCommitTransactionManager manager) {
        this.manager = manager;
    }

    public boolean prepare(String txnId) {
        try {
            TwoPhaseCommitTransaction transaction = manager.resume(txnId);
            transaction.prepare();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean validate(String txnId) {
        try {
            TwoPhaseCommitTransaction transaction = manager.resume(txnId);
            transaction.validate();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean commit(String txnId) {
        try {
            TwoPhaseCommitTransaction transaction = manager.resume(txnId);
            transaction.commit();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean rollback(String txnId) {
        try {
            TwoPhaseCommitTransaction transaction = manager.resume(txnId);
            transaction.rollback();
            return true;
        } catch (TransactionNotFoundException e) {
            // If the transaction is not found, ignore it
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Service
    public static class Mysql extends ScalarService {
        public Mysql(@Qualifier("mysqlScalar2pcManager") TwoPhaseCommitTransactionManager manager) {
            super(manager);
        }
    }

    @Service
    public static class Pg extends ScalarService {
        public Pg(@Qualifier("pgScalar2pcManager") TwoPhaseCommitTransactionManager manager) {
            super(manager);
        }
    }

}
