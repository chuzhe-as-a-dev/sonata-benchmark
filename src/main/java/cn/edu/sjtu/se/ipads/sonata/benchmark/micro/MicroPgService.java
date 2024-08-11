package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.lang.NonNull;
import org.springframework.lang.NonNullApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class MicroPgService {
    private final JdbcClient jdbcClient;
    private final JdbcTemplate jdbcTemplate;

    public MicroPgService(@Qualifier("pgDataSource") DataSource pgDataSource) {
        this.jdbcClient = JdbcClient.create(pgDataSource);
        this.jdbcTemplate = new JdbcTemplate(pgDataSource);
    }

    public void init(int tableSize) {
        jdbcClient.sql("create schema if not exists micro").update();
        jdbcClient.sql("drop table if exists micro.micro").update();
        jdbcClient.sql("""
                create table micro.micro (
                  key   integer not null primary key,
                  value integer not null )""").update();

        jdbcTemplate.update("set log_statement = 'mod'");
        jdbcTemplate.batchUpdate("insert into micro.micro (key, value) values (?, ?)",
                new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(@NonNull PreparedStatement ps, int i) throws SQLException {
                        ps.setInt(1, i);
                        ps.setInt(2, 0);
                    }

                    @Override
                    public int getBatchSize() {
                        return tableSize;
                    }
                });
    }

    @Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE)
    public void doBranch(int readNum, int writeNum, int tableSize) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        // Do read first
        for (int i = 0; i < readNum; i++) {
            int key = random.nextInt(tableSize);
            jdbcClient.sql("select value from micro.micro where key=:key")
                    .param("key", key)
                    .query(Integer.class)
                    .single();
        }

        // Do write then
        for (int i = 0; i < writeNum; i++) {
            int key = random.nextInt(tableSize);
            jdbcClient.sql("update micro.micro set value=value+1 where key=:key").param("key", key).update();
        }
    }
}
