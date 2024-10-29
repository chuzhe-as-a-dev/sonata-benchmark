package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.DbType;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.MysqlDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.MysqlRestorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.MysqlEpoxyTables;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.io.IOException;

@Service
public class TpccEpoxyMysqlService extends TpccEpoxyBranchService {

    private final JdbcClient jdbcClient;

    public TpccEpoxyMysqlService(Loader.MysqlEpoxy loader, MysqlDumper.Epoxy dumper, MysqlRestorer.Epoxy restorer,
            @Qualifier("mysqlDataSource") DataSource dataSource,
            @Qualifier("mysqlTxManager") PlatformTransactionManager transactionManager, MysqlEpoxyTables tables) {
        super(transactionManager, loader, dumper, restorer, dataSource, tables, DbType.MySQL);
        jdbcClient = JdbcClient.create(dataSource);
    }

    @Override
    public void init(int whCount, boolean clearHistories) throws Exception {
        super.init(whCount, clearHistories);

        // Unlike PG, MySQL does not have helpers, and it needs to purge binary logs as soon as possible, so we call it
        // for every init
        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);
    }

    @Override
    public void restore(int whCount) throws IOException, InterruptedException {
        super.restore(whCount);

        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);
    }

    @Override
    public void resetAndDump(int warehouses) throws Exception {
        super.resetAndDump(warehouses);

        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);
    }
}
