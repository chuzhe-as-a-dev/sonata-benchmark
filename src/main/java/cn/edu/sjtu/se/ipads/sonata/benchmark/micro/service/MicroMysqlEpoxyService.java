package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.EpoxyRow;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.BranchResult;
import cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.TxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.exception.WriteLockUnavailableException;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import cn.edu.sjtu.se.ipads.sonata.util.SanityCheckers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class MicroMysqlEpoxyService {
    private final JdbcClient jdbcClient;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    private int numTable;

    public MicroMysqlEpoxyService(@Qualifier("mysqlDataSource") DataSource mysqlDataSource) {
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
        this.namedParameterJdbcTemplate = new NamedParameterJdbcTemplate(mysqlDataSource);
    }

    public void init(int tables, int tableSize) {
        SanityCheckers.mysqlInitCheck(jdbcClient);

        numTable = tables;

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
                List<EpoxyRow> rows = new ArrayList<>();
                for (int rowId = existingSize; rowId < tableSize; rowId++) {
                    rows.add(new EpoxyRow(String.valueOf(rowId), 0, Long.MAX_VALUE, rowId, 0));
                }

                // language=GenericSQL (to prevent table lookup with the unformatted name)
                namedParameterJdbcTemplate.batchUpdate("""
                                insert into `micro-epoxy-%d` (__apiaryID__, __beginVersion__, __endVersion__, `key`, value)
                                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :key, :value)""".formatted(i),
                        SqlParameterSourceUtils.createBatch(rows));
            }
        }
    }

    public BranchResult doEpoxyBranch(int tableId, List<Integer> readSet, List<Integer> writeSet, TxnContext context) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, context);

        // Do read first
        for (int key : readSet) {
            String sql =
                    "select value from `micro-epoxy-" + tableId + "` where `key`=?" + secondaryTxnContext.epoxyFilter();
            var epoxyParams = secondaryTxnContext.epoxyParams();
            try {
                jdbcClient.sql(sql).param(key).params(epoxyParams).query(Integer.class).single();
            } catch (IncorrectResultSizeDataAccessException e) {
                System.out.println("sql = " + sql);
                System.out.println("key = " + key);
                System.out.println("epoxyParams = " + epoxyParams);
                throw e;
            }
        }

        // Do write then
        try {
            for (int key : writeSet) {
                // Epoxy cannot do an increment without reading first, so we just set the value to a random integer.
                secondaryTxnContext.upsert(DbType.MySQL, "`micro-epoxy-" + tableId + "`", String.valueOf(key), key,
                        ThreadLocalRandom.current().nextInt());
            }
        } catch (WriteLockUnavailableException e) {
            return new BranchResult(false, secondaryTxnContext.getWrittenKeys());
        }

        return new BranchResult(true, secondaryTxnContext.getWrittenKeys());
    }

    public void consistencyAudit() {
        for (int i = 0; i < numTable; i++) {
            // language=GenericSQL (to prevent table lookup with the unformatted name)
            var stmt = """
                    select exists(select 1
                                  from `micro-epoxy-%d`
                                  where __endVersion__ = :end
                                  group by __apiaryID__
                                  having count(*) > 1)""".formatted(i);
            var bad = jdbcClient.sql(stmt).param("end", Long.MAX_VALUE).query(Boolean.class).single();
            if (bad) {
                throw new RuntimeException("consistency audit failed");
            }
        }
    }

}
