package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.exception;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.PrimaryTxnContext;
import org.springframework.transaction.TransactionException;

public class EpoxyPrimaryException extends TransactionException {

    protected final PrimaryTxnContext primaryTxnContext;

    public EpoxyPrimaryException(PrimaryTxnContext primaryTxnContext, String msg) {
        super(msg);
        this.primaryTxnContext = primaryTxnContext;
    }

    public EpoxyPrimaryException(PrimaryTxnContext primaryTxnContext, String msg, Throwable cause) {
        super(msg, cause);
        this.primaryTxnContext = primaryTxnContext;
    }
}
