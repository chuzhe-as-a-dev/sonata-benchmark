package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.LoaderPg;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;

@Service
public class TpccPgService {

    private final LoaderPg pgLoader;

    private final JdbcClient jdbcClient;
    private final JdbcTemplate jdbcTemplate;

    public TpccPgService(LoaderPg pgLoader, @Qualifier("pgDataSource") DataSource mysqlDataSource) {
        this.pgLoader = pgLoader;
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
        this.jdbcTemplate = new JdbcTemplate(mysqlDataSource);
    }

    public void init(int warehouses, boolean clearHistories) {
        pgLoader.init(warehouses, clearHistories);
    }
}
