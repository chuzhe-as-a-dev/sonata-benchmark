package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.DbType;
import lombok.Setter;

abstract public class EpoxyTxnCallbackV2 {

    @Setter
    protected WithTxnContext.TxnContext txnContext;

    abstract protected boolean hasNext();

    abstract protected WithBranchResult<DbType> doNext();
}
