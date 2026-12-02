package cn.edu.sjtu.se.ipads.sonata.exception;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import org.springframework.transaction.TransactionException;

public class GlobalTransactionRollbackException extends TransactionException {
    private final AttemptOutcome outcome;

    public GlobalTransactionRollbackException(Throwable cause) {
        this(AttemptOutcome.RETRYABLE_FAILURE, "Global transaction aborted.", cause);
    }

    public GlobalTransactionRollbackException(String message) {
        this(AttemptOutcome.RETRYABLE_FAILURE, message, null);
    }

    public GlobalTransactionRollbackException(AttemptOutcome outcome, Throwable cause) {
        this(outcome, "Global transaction aborted.", cause);
    }

    public GlobalTransactionRollbackException(AttemptOutcome outcome, String message) {
        this(outcome, message, null);
    }

    private GlobalTransactionRollbackException(AttemptOutcome outcome, String message, Throwable cause) {
        super(message, cause);
        if (outcome == null || outcome == AttemptOutcome.SUCCESS) {
            throw new IllegalArgumentException("A rollback must have a failure outcome");
        }
        this.outcome = outcome;
    }

    public AttemptOutcome outcome() {
        return outcome;
    }
}
