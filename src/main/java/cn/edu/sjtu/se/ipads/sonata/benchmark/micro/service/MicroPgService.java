package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.Row;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
public class MicroPgService extends MicroServiceBase {
    private final JdbcClient jdbcClient;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public MicroPgService(@Qualifier("pgSeataDataSource") DataSource dataSource) {
        super(dataSource);
        this.jdbcClient = JdbcClient.create(dataSource);
        this.namedParameterJdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
    }

    // for use in epoxy pg service for colocated branches. it needs to use a jdbc client created with non-seata pg data source.
    public static void doBranchImpl(int tableId, List<Integer> readSet, List<Integer> writeSet, JdbcClient jdbcClient) {
        // Do read first
        for (int key : readSet) {
            jdbcClient.sql("select value from micro.\"micro-" + tableId + "\" where key=?")
                    .param(key)
                    .query(Integer.class)
                    .single();
        }

        // Do write then
        for (int key : writeSet) {
            jdbcClient.sql("update micro.\"micro-" + tableId + "\" set value=? where key=?")
                    .param(ThreadLocalRandom.current().nextInt())
                    .param(key)
                    .update();
        }
    }

    public void init(int tables, int tableSize, boolean drop) {
        jdbcClient.sql("create schema if not exists micro").update();

        for (int i = 0; i < tables; i++) {
            ticketRoutines.prepare(i);

            if (drop) {
                jdbcClient.sql("drop table if exists micro.\"micro-" + i + "\"").update();
            }

            // language=PostgreSQL
            jdbcClient.sql("""
                    create table if not exists micro."micro-%d"
                    (
                        key   integer not null primary key,
                        value integer not null
                    )""".formatted(i)).update();

            int existingSize = jdbcClient.sql("select count(*) from micro.\"micro-" + i + "\"")
                    .query(Integer.class)
                    .single();
            if (existingSize < tableSize) {
                List<Row> rows = new ArrayList<>();
                for (int rowId = existingSize; rowId < tableSize; rowId++) {
                    rows.add(new Row(rowId, 0));
                }

                namedParameterJdbcTemplate.batchUpdate(
                        "insert into micro.\"micro-" + i + "\" (key, value) values (:key, :value)",
                        SqlParameterSourceUtils.createBatch(rows));
            }
        }
    }

    @Override
    public void doBranch(int tableId, List<Integer> readSet, List<Integer> writeSet) {
        doBranchImpl(tableId, readSet, writeSet, jdbcClient);
    }

    @Transactional(value = "pgSeataTxManager")
    @Override
    public void doBranchTxn(int tableId, List<Integer> readSet, List<Integer> writeSet, Long ts) {
        super.doBranchTxn(tableId, readSet, writeSet, ts);
    }

}
