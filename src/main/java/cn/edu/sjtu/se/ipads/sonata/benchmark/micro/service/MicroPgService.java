package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

@Service
public class MicroPgService {
    private final JdbcClient jdbcClient;
    private final JdbcTemplate jdbcTemplate;

    public MicroPgService(@Qualifier("pgSeataDataSource") DataSource pgDataSource) {
        this.jdbcClient = JdbcClient.create(pgDataSource);
        this.jdbcTemplate = new JdbcTemplate(pgDataSource);
    }

    public void init(int tables, int tableSize) {
        jdbcClient.sql("create schema if not exists micro").update();

        for (int i = 0; i < tables; i++) {
            boolean exists = jdbcClient.sql("select exists (select 1 from pg_tables where tablename = 'micro-" + i + "' )")
                    .query(Boolean.class)
                    .single();
            if (!exists) {
                jdbcClient.sql("""
                        create table micro."micro-""" + i + """
                        " (key   integer not null primary key,
                           value integer not null )""").update();
            }

            int existingSize = jdbcClient.sql("select count(*) from micro.\"micro-" + i + "\"")
                    .query(Integer.class)
                    .single();
            if (existingSize > tableSize) {
                jdbcClient.sql("delete from micro.\"micro-" + i + "\" where key > :table_size")
                        .param("table_size", tableSize)
                        .update();
            } else {
                jdbcTemplate.batchUpdate("insert into micro.\"micro-" + i + "\" (key, value) values (?, ?)",
                        new BatchPreparedStatementSetter() {
                            @Override
                            public void setValues(@NonNull PreparedStatement ps, int i) throws SQLException {
                                ps.setInt(1, existingSize + i);
                                ps.setInt(2, 0);
                            }

                            @Override
                            public int getBatchSize() {
                                return tableSize - existingSize;
                            }
                        });
            }
        }
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doBranch(int tableId, List<Integer> readSet, List<Integer> writeSet) {
        // Do read first
        for (int key : readSet) {
            jdbcClient.sql("select value from micro.\"micro-" + tableId + "\" where key=:key")
                    .param("key", key)
                    .query(Integer.class)
                    .single();
        }

        // Do write then
        for (int key : writeSet) {
            jdbcClient.sql("update micro.\"micro-" + tableId + "\" set value=value+1 where key=:key")
                    .param("key", key)
                    .update();
        }
    }
}
