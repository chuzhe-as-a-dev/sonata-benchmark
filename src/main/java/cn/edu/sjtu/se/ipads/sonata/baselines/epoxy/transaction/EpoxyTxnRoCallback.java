package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction;

import cn.edu.sjtu.se.ipads.sonata.util.DbType;

abstract public class EpoxyTxnRoCallback {
    protected final WithTxnContext.TxnContext txnContext;

    protected EpoxyTxnRoCallback(WithTxnContext.TxnContext txnContext) {
        this.txnContext = txnContext;
    }

    abstract protected boolean hasNext();

    abstract protected WithBranchResult<DbType> doNext();

}
