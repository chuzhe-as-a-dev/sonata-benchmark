package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.epoxy;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.EpoxyRow;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
public class MicroEpoxyMysqlService {
    private final JdbcClient jdbcClient;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final PlatformTransactionManager transactionManager;

    private int numTable;

    public MicroEpoxyMysqlService(@Qualifier("mysqlDataSource") DataSource mysqlDataSource,
            @Qualifier("mysqlTxManager") PlatformTransactionManager transactionManager) {
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
        this.namedParameterJdbcTemplate = new NamedParameterJdbcTemplate(mysqlDataSource);
        this.transactionManager = transactionManager;
    }

    public void init(int tables, int tableSize, boolean drop) {
        Routines.cleanMysqlBinLogs(jdbcClient);

        numTable = tables;

        for (int i = 0; i < tables; i++) {

            if (drop) {
                jdbcClient.sql("drop table if exists `micro-epoxy-" + i + "`").update();
            }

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

            // reset versions, we keep the newest version so that gc never deletes
            // language=MySQL
            jdbcClient.sql("""
                    with numbered_micro as (select `key`                                                                 as k,
                                                   __beginVersion__                                                      as b,
                                                   row_number() over (partition by `key` order by __beginVersion__ desc) as rn
                                            from `micro-epoxy-%d`)
                    delete
                    from `micro-epoxy-%d` m
                    where exists(select 1
                                 from numbered_micro n
                                 where m.`key` = n.k
                                   and m.__beginVersion__ = n.b
                                   and n.rn > 1)""".formatted(i, i)).update();
            jdbcClient.sql("""
                    update `micro-epoxy-%d`
                    set __beginVersion__ = :begin,
                        __endVersion__   = :end
                    where __beginVersion__ != :begin
                       or __endVersion__ != :end""".formatted(i))
                    .param("begin", 0)
                    .param("end", Long.MAX_VALUE)
                    .update();

            // then add new rows if necessary
            int existingSize = jdbcClient.sql("select count(distinct `key`) from `micro-epoxy-" + i + "`")
                    .query(Integer.class)
                    .single();
            if (existingSize < tableSize) {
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

    public WithBranchResult<Void> doEpoxyBranch(int tableId, List<Integer> readSet, List<Integer> writeSet,
            WithTxnContext.TxnContext context) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, context, transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            // Do read first
            for (int key : readSet) {
                String sql = "select value from `micro-epoxy-" + tableId + "` where `key`=?" +
                             secondaryTxnContext.getFilterClause();
                jdbcClient.sql(sql)
                        .param(key)
                        .params(secondaryTxnContext.getFilterParams())
                        .query(Integer.class)
                        .single();
            }

            // Do write then
            for (int key : writeSet) {
                // Epoxy cannot do an increment without reading first, so we just set the value to a random integer.
                secondaryTxnContext.upsert(DbType.MySQL, "`micro-epoxy-" + tableId + "`", String.valueOf(key), key,
                        ThreadLocalRandom.current().nextInt());
            }
            return null;
        });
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
