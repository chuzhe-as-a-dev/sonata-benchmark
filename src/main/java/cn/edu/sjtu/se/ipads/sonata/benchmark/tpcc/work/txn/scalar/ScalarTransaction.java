package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.scalar;

import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;

abstract public class ScalarTransaction {

    protected final boolean useTableIndex = false;  // ScalarDB's default
    protected final boolean isNpOnly = false;  // new order & payment only

    protected final DbType dbType;
    protected final TwoPhaseCommitTransactionManager manager;

    public ScalarTransaction(DbType dbType, TwoPhaseCommitTransactionManager manager) {
        this.dbType = dbType;
        this.manager = manager;
    }

}
