package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.epoxy.MysqlTxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.PgTxnContext;
import cn.edu.sjtu.se.ipads.sonata.util.SanityCheckers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class MicroMysqlEpoxyService {
    private final JdbcClient jdbcClient;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    record MicroRow(String __apiaryID__, long __beginVersion__, long __endVersion__, int key, int value) {
    }

    public MicroMysqlEpoxyService(@Qualifier("mysqlDataSource") DataSource mysqlDataSource) {
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
        this.namedParameterJdbcTemplate = new NamedParameterJdbcTemplate(mysqlDataSource);
    }

    public void init(int tables, int tableSize) {
        for (int i = 0; i < tables; i++) {
            // language=MySQL
            jdbcClient.sql("""
                    create table if not exists `micro-epoxy-%d`
                    (
                        __apiaryID__     varchar(256) not null,
                        __beginVersion__ bigint,
                        __endVersion__   bigint,
                        `key`            int          not null,
                        value            int          not null,
                        primary key (`key`, __beginVersion__),
                        key (__apiaryID__),
                        key (__beginVersion__),
                        key (__endVersion__)
                    )""".formatted(i)).update();
            int existingSize = jdbcClient.sql("select count(distinct `key`) from `micro-epoxy-" + i + "`")
                    .query(Integer.class)
                    .single();
            if (existingSize > tableSize) {
                jdbcClient.sql("delete from `micro-epoxy-" + i + "` where `key` >= :table_size")
                        .param("table_size", tableSize)
                        .update();
            } else {
                List<MicroRow> rows = new ArrayList<>();
                for (int rowId = existingSize; rowId < tableSize; rowId++) {
                    rows.add(new MicroRow(String.valueOf(rowId), 0, Long.MAX_VALUE, rowId, 0));
                }

                // language=MySQL
                namedParameterJdbcTemplate.batchUpdate("""
                                insert into `micro-epoxy-%d` (__apiaryID__, __beginVersion__, __endVersion__, `key`, value)
                                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :key, :value)""".formatted(i),
                        SqlParameterSourceUtils.createBatch(rows));
            }
        }

        SanityCheckers.mysqlInitCheck(jdbcClient);
    }

    public Map<String, List<String>> doEpoxyBranch(int tableId, List<Integer> readSet, List<Integer> writeSet,
                                                   PgTxnContext.TxnContext context) {
        MysqlTxnContext mysqlTxnContext = new MysqlTxnContext(jdbcClient, context);

        // Do read first
        for (int key : readSet) {
            String sql =
                    "select value from `micro-epoxy-" + tableId + "` where `key`=?" + mysqlTxnContext.epoxyFilter();
            var epoxyParams = mysqlTxnContext.epoxyParams();
            try {
                jdbcClient.sql(sql).param(key).params(epoxyParams).query(Integer.class).single();
            } catch (Exception e) {
                throw e;
            }
        }

        // Do write then
        for (int key : writeSet) {
            // Epoxy cannot do an increment without reading first, so we just set the value to a random integer.
            mysqlTxnContext.upsert("`micro-epoxy-" + tableId + "`", String.valueOf(key), key,
                    ThreadLocalRandom.current().nextInt());
        }

        return mysqlTxnContext.getWrittenKeys();
    }

    public boolean doEpoxyValidate(Map<String, List<String>> writtenKeys, PgTxnContext.TxnContext context) {
        MysqlTxnContext mysqlTxnContext = new MysqlTxnContext(jdbcClient, context);
        return mysqlTxnContext.validate(writtenKeys);
    }

    public void doEpoxyCommit(Map<String, List<String>> writtenKeys, PgTxnContext.TxnContext context) {
        MysqlTxnContext mysqlTxnContext = new MysqlTxnContext(jdbcClient, context);
        mysqlTxnContext.commit(writtenKeys);
    }

    public void doEpoxyRollback(Map<String, List<String>> writtenKeys, PgTxnContext.TxnContext context) {
        MysqlTxnContext mysqlTxnContext = new MysqlTxnContext(jdbcClient, context);
        mysqlTxnContext.rollback(writtenKeys);
    }
}
