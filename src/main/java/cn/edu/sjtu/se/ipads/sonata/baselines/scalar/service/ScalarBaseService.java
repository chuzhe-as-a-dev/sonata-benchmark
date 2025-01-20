package cn.edu.sjtu.se.ipads.sonata.baselines.scalar.service;

import com.scalar.db.api.TwoPhaseCommitTransaction;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionNotFoundException;

public class ScalarBaseService {

    protected final TwoPhaseCommitTransactionManager manager;

    ScalarBaseService(TwoPhaseCommitTransactionManager manager) {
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

}
