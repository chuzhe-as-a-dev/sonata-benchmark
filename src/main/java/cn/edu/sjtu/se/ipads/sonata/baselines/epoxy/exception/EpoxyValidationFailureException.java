package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.exception;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.PrimaryTxnContext;

public class EpoxyValidationFailureException extends EpoxyPrimaryException {

    public EpoxyValidationFailureException(PrimaryTxnContext primaryTxnContext) {
        super(primaryTxnContext, "Epoxy validation failed with primary context: " + primaryTxnContext);
    }

}
