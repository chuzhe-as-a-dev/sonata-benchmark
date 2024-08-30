package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.PgLoader;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;

@Service
public class TpccPgService {

    private final PgLoader pgLoader;

    private final JdbcClient jdbcClient;
    private final JdbcTemplate jdbcTemplate;

    public TpccPgService(PgLoader pgLoader, @Qualifier("pgDataSource") DataSource mysqlDataSource) {
        this.pgLoader = pgLoader;
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
        this.jdbcTemplate = new JdbcTemplate(mysqlDataSource);
    }

    public void init(int warehouses) {
        pgLoader.init(warehouses);
    }
}
