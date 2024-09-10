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
public class MicroMysqlService {
    private final JdbcClient jdbcClient;
    private final JdbcTemplate jdbcTemplate;


    public MicroMysqlService(@Qualifier("mysqlDataSource") DataSource mysqlDataSource) {
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
        this.jdbcTemplate = new JdbcTemplate(mysqlDataSource);
    }

    public void init(int tables, int tableSize) {
        for (int i = 0; i < tables; i++) {
            jdbcClient.sql("""
                    create table if not exists `micro-""" + i + """
                    ` (`key`   int not null primary key,
                       `value` int not null )""").update();

            int existingSize = jdbcClient.sql("select count(*) from `micro-" + i + "`").query(Integer.class).single();
            if (existingSize > tableSize) {
                jdbcClient.sql("delete from `micro-" + i + "` where `key` >= :table_size")
                        .param("table_size", tableSize)
                        .update();
            } else {
                jdbcTemplate.batchUpdate("insert into `micro-" + i + "` (`key`, value) values (?, ?)",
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

        // Purge binary logs to avoid out-of-disk-space
        jdbcClient.sql("purge binary logs before now()").update();
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void doBranch(int tableId, List<Integer> readSet, List<Integer> writeSet) {
        // Do read first
        for (int key : readSet) {
            jdbcClient.sql("select value from `micro-" + tableId + "` where `key`=:key")
                    .param("key", key)
                    .query(Integer.class)
                    .single();
        }

        // Do write then
        for (int key : writeSet) {
            jdbcClient.sql("update `micro-" + tableId + "` set value=value+1 where `key`=:key")
                    .param("key", key)
                    .update();
        }
    }
}
