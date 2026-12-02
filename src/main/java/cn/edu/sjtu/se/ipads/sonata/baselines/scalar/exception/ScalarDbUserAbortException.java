package cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;

public class ScalarDbUserAbortException extends Exception {
    private final AttemptOutcome outcome;

    public ScalarDbUserAbortException(String message) {
        this(AttemptOutcome.RETRYABLE_FAILURE, message);
    }

    public ScalarDbUserAbortException(AttemptOutcome outcome, String message) {
        super(message);
        if (outcome == null || outcome == AttemptOutcome.SUCCESS) {
            throw new IllegalArgumentException("A user abort must have a failure outcome");
        }
        this.outcome = outcome;
    }

    public AttemptOutcome outcome() {
        return outcome;
    }
}
