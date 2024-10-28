package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.exception;

import org.springframework.transaction.TransactionException;

public class EpoxySnapshotIsolationAnomalyException extends TransactionException {
    public EpoxySnapshotIsolationAnomalyException(String message) {
        super(message);
    }
}
