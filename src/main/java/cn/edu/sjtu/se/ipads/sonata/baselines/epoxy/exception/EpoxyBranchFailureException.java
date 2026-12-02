package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.exception;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.PrimaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;

public class EpoxyBranchFailureException extends EpoxyPrimaryException {
    private final AttemptOutcome outcome;

    public EpoxyBranchFailureException(PrimaryTxnContext primaryTxnContext, AttemptOutcome outcome) {
        super(primaryTxnContext, "An Epoxy branch failed with primary context: " + primaryTxnContext);
        this.outcome = outcome;
    }

    public AttemptOutcome outcome() {
        return outcome;
    }

}
