package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.EpoxyRow;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
import cn.edu.sjtu.se.ipads.sonata.epoxy.EpoxyTxnCallback;
import cn.edu.sjtu.se.ipads.sonata.epoxy.EpoxyTxnTemplate;
import cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.TxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import cn.edu.sjtu.se.ipads.sonata.util.Routines;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService.makeWorkingSet;

@Service
public class MicroEpoxyPgService extends OutboundService {
    private final JdbcClient jdbcClient;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final PlatformTransactionManager transactionManager;
    private final EpoxyTxnTemplate epoxyTxnTemplate;

    private int numTable;

    public MicroEpoxyPgService(@Qualifier("pgDataSource") DataSource pgDataSource,
            @Qualifier("pgTxManager") PlatformTransactionManager transactionManager,
            EpoxyTxnTemplate epoxyTxnTemplate) {
        this.jdbcClient = JdbcClient.create(pgDataSource);
        this.namedParameterJdbcTemplate = new NamedParameterJdbcTemplate(pgDataSource);
        this.transactionManager = transactionManager;
        this.epoxyTxnTemplate = epoxyTxnTemplate;

        // Aborting uncommitted prepared only here (not every time init is called), due to sharing helpers whose life
        // span exceeds individual transactions.
        Routines.cleanPgXaTxns(jdbcClient);
    }

    public void init(int tables, int tableSize) {
        numTable = tables;

        jdbcClient.sql("create schema if not exists micro").update();

        for (int i = 0; i < tables; i++) {
            // language=PostgreSQL
            var table = """
                    create table if not exists micro."micro-epoxy-%d"
                     (
                         __apiaryID__     text not null,
                         __beginVersion__ bigint not null,
                         __endVersion__   bigint not null,
                         key   integer not null,
                         value integer not null,
                         primary key (key, __beginVersion__)
                     )""".formatted(i);
            var index1 = "create index if not exists apiaryID on micro.\"micro-epoxy-" + i + "\" (__apiaryID__)";
            var index2 =
                    "create index if not exists beginVersion on micro.\"micro-epoxy-" + i + "\" (__beginVersion__)";
            var index3 = "create index if not exists endVersion on micro.\"micro-epoxy-" + i + "\" (__endVersion__)";
            jdbcClient.sql(table).update();
            jdbcClient.sql(index1).update();
            jdbcClient.sql(index2).update();
            jdbcClient.sql(index3).update();

            int existingSize = jdbcClient.sql("select count(distinct key) from micro.\"micro-epoxy-" + i + "\"")
                    .query(Integer.class)
                    .single();
            if (existingSize < tableSize) {
                List<EpoxyRow> rows = new ArrayList<>();
                for (int rowId = existingSize; rowId < tableSize; rowId++) {
                    rows.add(new EpoxyRow(String.valueOf(rowId), 0, Long.MAX_VALUE, rowId, 0));
                }

                // language=GenericSQL (to prevent table lookup with the unformatted name)
                namedParameterJdbcTemplate.batchUpdate("""
                                insert into micro."micro-epoxy-%d" (__apiaryID__, __beginVersion__, __endVersion__, key, value)
                                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :key, :value)""".formatted(i),
                        SqlParameterSourceUtils.createBatch(rows));
            }
        }
    }

    public void doWork(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, int tableSize) {
        epoxyTxnTemplate.execute(new EpoxyTxnCallback() {
            private final Set<Integer> usedKeys = new HashSet<>();
            private int currentBranch = 0;

            @Override
            protected boolean hasNext() {
                return currentBranch < branches;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                var readSet = makeWorkingSet(readsPerBranch, tableSize, usedKeys);
                var writeSet = makeWorkingSet(writesPerBranch, tableSize, usedKeys);

                boolean callPg = ThreadLocalRandom.current().nextInt(100) < pgPercentage;
                String url = callPg ? "/micro/epoxy/pg/branch" : "/micro/epoxy/mysql/branch";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                var typeRef = new ParameterizedTypeReference<WithBranchResult<Void>>() {
                };
                var branchResult = client.post()
                        .uri(url)
                        .body(primaryTxnContext.wrap(
                                new MicroRootService.BranchRequest(currentBranch, readSet, writeSet)))
                        .retrieve()
                        .body(typeRef);
                Objects.requireNonNull(branchResult,
                        "Micro benchmark %d-th epoxy branch response body unavailable".formatted(currentBranch));

                currentBranch++;
                return branchResult.result().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        });
    }

    public WithBranchResult<Void> doEpoxyBranch(int tableId, List<Integer> readSet, List<Integer> writeSet,
            TxnContext context) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, context, transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            // Do read first
            for (int key : readSet) {
                String sql = "select value from micro.\"micro-epoxy-" + tableId + "\" where key=?" +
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
                secondaryTxnContext.upsert(DbType.PG, "micro.\"micro-epoxy-" + tableId + "\"", String.valueOf(key), key,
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
                                  from micro."micro-epoxy-%d"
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
