package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Tables;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;

public class Transaction {
    public enum TxnType {NO, PAY, DEL, SL, OS}

    protected final Logger logger = LoggerFactory.getLogger(getClass());

    protected final Tables tables;
    protected final JdbcClient jdbcClient;
    protected final NamedParameterJdbcTemplate jdbcTemplate;


    public Transaction(Tables tables, DataSource dataSource) {
        this.tables = tables;
        this.jdbcClient = JdbcClient.create(dataSource);
        this.jdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
    }
}
