package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.exception;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.PrimaryTxnContext;

public class EpoxyBranchFailureException extends EpoxyPrimaryException {

    public EpoxyBranchFailureException(PrimaryTxnContext primaryTxnContext) {
        super(primaryTxnContext, "An Epoxy branch failed with primary context: " + primaryTxnContext);
    }

}
