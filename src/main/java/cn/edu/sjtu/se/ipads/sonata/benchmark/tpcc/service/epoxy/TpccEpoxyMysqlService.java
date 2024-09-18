package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.MysqlEpoxyLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.MysqlEpoxyTables;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import cn.edu.sjtu.se.ipads.sonata.util.SanityCheckers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;

@Service
public class TpccEpoxyMysqlService extends TpccEpoxyBranchService {

    private final JdbcClient jdbcClient;

    public TpccEpoxyMysqlService(MysqlEpoxyLoader loader, @Qualifier("mysqlDataSource") DataSource dataSource,
            MysqlEpoxyTables tables) {
        super(loader, dataSource, tables, DbType.MySQL);
        jdbcClient = JdbcClient.create(dataSource);
    }

    @Override
    public void init(int whCount, boolean clearHistories) throws Exception {
        super.init(whCount, clearHistories);

        // Unlike PG, MySQL does not have helpers, and it needs to purge binary logs as soon as possible, so we call it
        // for every init
        SanityCheckers.mysqlInitCheck(jdbcClient);
    }
}
