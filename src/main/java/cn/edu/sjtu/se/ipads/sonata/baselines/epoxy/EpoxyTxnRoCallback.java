package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.dto.TxnContext;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.dto.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;

abstract public class EpoxyTxnRoCallback {
    protected final TxnContext txnContext;

    protected EpoxyTxnRoCallback(TxnContext txnContext) {
        this.txnContext = txnContext;
    }

    abstract protected boolean hasNext();

    abstract protected WithBranchResult<DbType> doNext();

}
