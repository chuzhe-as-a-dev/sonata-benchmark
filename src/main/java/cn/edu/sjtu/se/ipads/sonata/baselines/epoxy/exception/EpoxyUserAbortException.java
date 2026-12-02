package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.exception;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import org.springframework.transaction.TransactionException;

public class EpoxyUserAbortException extends TransactionException {
    private final AttemptOutcome outcome;

    public EpoxyUserAbortException(AttemptOutcome outcome, String msg, Throwable cause) {
        super(msg, cause);
        if (outcome == null || outcome == AttemptOutcome.SUCCESS) {
            throw new IllegalArgumentException("A user abort must have a failure outcome");
        }
        this.outcome = outcome;
    }

    public AttemptOutcome outcome() {
        return outcome;
    }
}
