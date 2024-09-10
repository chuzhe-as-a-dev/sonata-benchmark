package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.util.SanityCheckers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

@Service
public class MicroMysqlService {
    private final JdbcClient jdbcClient;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    record MicroRow(long __beginVersion__, long __endVersion__, int key, int value) {
    }

    public MicroMysqlService(@Qualifier("mysqlSeataDataSource") DataSource mysqlDataSource) {
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
        this.namedParameterJdbcTemplate = new NamedParameterJdbcTemplate(mysqlDataSource);
    }

    public void init(int tables, int tableSize) {
        for (int i = 0; i < tables; i++) {
            // language=MySQL
            jdbcClient.sql("""
                    create table if not exists `micro-%d`
                    (
                        `key`   int not null primary key,
                        `value` int not null
                    )""".formatted(i)).update();

            int existingSize = jdbcClient.sql("select count(*) from `micro-" + i + "`").query(Integer.class).single();
            if (existingSize > tableSize) {
                jdbcClient.sql("delete from `micro-" + i + "` where `key` >= :table_size")
                        .param("table_size", tableSize)
                        .update();
            } else {
                List<MicroRow> rows = new ArrayList<>();
                for (int rowId = existingSize; rowId < tables; rowId++) {
                    rows.add(new MicroRow(0, Long.MAX_VALUE, rowId, 0));
                }

                // language=MySQL
                namedParameterJdbcTemplate.batchUpdate(
                        "insert into `micro-%d` (`key`, value) values (:key, :value)".formatted(i),
                        SqlParameterSourceUtils.createBatch(rows));
            }
        }

        SanityCheckers.mysqlInitCheck(jdbcClient);
    }

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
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
