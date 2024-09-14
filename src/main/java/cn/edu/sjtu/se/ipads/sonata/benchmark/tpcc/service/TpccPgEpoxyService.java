package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.PgEpoxyLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.PgTables;
import cn.edu.sjtu.se.ipads.sonata.util.SanityCheckers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;

@Service
public class TpccPgEpoxyService extends TpccBranchService {

    public TpccPgEpoxyService(PgEpoxyLoader loader, @Qualifier("pgDataSource") DataSource dataSource, PgTables tables) {
        super(loader, dataSource, tables);
        JdbcClient jdbcClient = JdbcClient.create(dataSource);

        // Aborting uncommitted prepared only here (not every time init is called), due to sharing helpers whose life
        // span exceeds individual transactions.
        SanityCheckers.pgInitCheck(jdbcClient);
    }

    @Override
    public void init(int whCount, boolean clearHistories) {
        super.init(whCount, clearHistories);
    }

}
