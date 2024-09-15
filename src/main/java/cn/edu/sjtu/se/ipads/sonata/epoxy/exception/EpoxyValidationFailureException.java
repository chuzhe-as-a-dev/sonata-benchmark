package cn.edu.sjtu.se.ipads.sonata.epoxy.exception;

import cn.edu.sjtu.se.ipads.sonata.epoxy.PrimaryTxnContext;

public class EpoxyValidationFailureException extends EpoxyPrimaryException {

    public EpoxyValidationFailureException(PrimaryTxnContext primaryTxnContext) {
        super(primaryTxnContext, "Epoxy validation failed with primary context: " + primaryTxnContext);
    }

}
