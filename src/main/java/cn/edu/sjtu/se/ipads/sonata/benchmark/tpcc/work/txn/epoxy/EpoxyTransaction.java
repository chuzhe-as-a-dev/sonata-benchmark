package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.DbType;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;

import javax.sql.DataSource;

public class EpoxyTransaction extends Transaction {

    protected final DbType dbType;

    public EpoxyTransaction(Tables tables, DataSource dataSource, DbType dbType) {
        super(tables, dataSource);
        this.dbType = dbType;
    }

}
