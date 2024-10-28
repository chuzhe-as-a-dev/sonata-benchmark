package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.TicketRoutines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.Row;
import cn.edu.sjtu.se.ipads.sonata.util.Routines;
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
import java.util.concurrent.ThreadLocalRandom;

@Service
public class MicroMysqlService {
    private final JdbcClient jdbcClient;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final TicketRoutines ticketRoutines;

    public MicroMysqlService(@Qualifier("mysqlSeataDataSource") DataSource dataSource) {
        this.jdbcClient = JdbcClient.create(dataSource);
        this.namedParameterJdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
        this.ticketRoutines = new TicketRoutines(dataSource);
    }

    public void init(int tables, int tableSize, boolean drop) {
        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);

        // Normal tables
        for (int i = 0; i < tables; i++) {

            if (drop) {
                jdbcClient.sql("drop table if exists `micro-" + i + "`").update();
            }

            // language=MySQL
            jdbcClient.sql("""
                    create table if not exists `micro-%d`
                    (
                        `key`   int not null primary key,
                        `value` int not null
                    )""".formatted(i)).update();
            int existingSize = jdbcClient.sql("select count(*) from `micro-" + i + "`").query(Integer.class).single();
            if (existingSize < tableSize) {
                List<Row> rows = new ArrayList<>();
                for (int rowId = existingSize; rowId < tableSize; rowId++) {
                    rows.add(new Row(rowId, 0));
                }

                // language=MySQL
                //noinspection SqlResolve
                namedParameterJdbcTemplate.batchUpdate(
                        "insert into `micro-%d` (`key`, value) values (:key, :value)".formatted(i),
                        SqlParameterSourceUtils.createBatch(rows));
            }
        }
    }

    public void doBranch(int tableId, List<Integer> readSet, List<Integer> writeSet) {
        // Do read first
        for (int key : readSet) {
            jdbcClient.sql("select value from `micro-" + tableId + "` where `key`=?")
                    .param(key)
                    .query(Integer.class)
                    .single();
        }

        // Do write then
        for (int key : writeSet) {
            jdbcClient.sql("update `micro-" + tableId + "` set value=? where `key`=?")
                    .param(ThreadLocalRandom.current().nextInt())
                    .param(key)
                    .update();
        }
    }

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doBranchTxn(int tableId, List<Integer> readSet, List<Integer> writeSet, Long ts) {
        if (ts != null) {
            ticketRoutines.takeTicket(tableId, ts);
        }

        doBranch(tableId, readSet, writeSet);
    }

}
