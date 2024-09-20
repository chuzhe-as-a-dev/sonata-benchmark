package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;

public class Transaction {
    protected final Tables tables;
    protected final JdbcClient jdbcClient;
    protected final NamedParameterJdbcTemplate jdbcTemplate;
    public Transaction(Tables tables, DataSource dataSource) {
        this.tables = tables;
        this.jdbcClient = JdbcClient.create(dataSource);
        this.jdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
    }


    public enum TxnType {NO, PAY, OS, DEL, SL}
}
