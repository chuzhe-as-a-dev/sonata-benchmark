package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.EpoxyProperties;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.*;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.EpoxyRow;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroPgService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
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
    private final EpoxyProperties epoxyProperties;

    private int numTable;

    public MicroEpoxyPgService(@Qualifier("pgDataSource") DataSource pgDataSource,
            @Qualifier("pgTxManager") PlatformTransactionManager transactionManager,
            EpoxyTxnTemplate epoxyTxnTemplate, EpoxyProperties epoxyProperties) {
        this.jdbcClient = JdbcClient.create(pgDataSource);
        this.namedParameterJdbcTemplate = new NamedParameterJdbcTemplate(pgDataSource);
        this.transactionManager = transactionManager;
        this.epoxyTxnTemplate = epoxyTxnTemplate;
        this.epoxyProperties = epoxyProperties;

        // Aborting uncommitted prepared only here (not every time init is called), due to sharing helpers whose life
        // span exceeds individual transactions.
        Routines.cleanPgXaTxns(jdbcClient);
    }

    public void init(int tables, int tableSize, boolean drop) {
        numTable = tables;

        jdbcClient.sql("create schema if not exists micro_epoxy").update();

        for (int i = 0; i < tables; i++) {
            String tableName = "micro_" + i;

            if (drop) {
                jdbcClient.sql("drop table if exists micro_epoxy." + tableName).update();
            }

            // language=PostgreSQL
            var table = """
                    create table if not exists micro_epoxy.%s
                    (
                        __apiaryID__     text not null,
                        __beginVersion__ bigint not null,
                        __endVersion__   bigint not null,
                        key   integer not null,
                        value integer not null,
                        primary key (key, __beginVersion__)
                    )""";
            // language=PostgreSQL
            var index1 = "create index if not exists %s_apiaryID_index on micro_epoxy.%s (__apiaryID__)";
            // language=PostgreSQL
            var index2 = "create index if not exists %s_beginVersion_index on micro_epoxy.%s (__beginVersion__)";
            // language=PostgreSQL
            var index3 = "create index if not exists %s_endVersion_index on micro_epoxy.%s (__endVersion__)";

            jdbcClient.sql(table.formatted(tableName)).update();
            jdbcClient.sql(index1.formatted(tableName, tableName)).update();
            jdbcClient.sql(index2.formatted(tableName, tableName)).update();
            jdbcClient.sql(index3.formatted(tableName, tableName)).update();

            // reset versions, we keep the newest version so that gc never deletes
            // language=PostgreSQL
            jdbcClient.sql("""
                    with numbered_micro as (select key                                                                 as k,
                                                   __beginVersion__                                                    as b,
                                                   row_number() over (partition by key order by __beginVersion__ desc) as rn
                                            from micro_epoxy.%s)
                    delete
                    from micro_epoxy.%s m
                    where exists(select 1
                                 from numbered_micro n
                                 where m.key = n.k
                                   and m.__beginVersion__ = n.b
                                   and n.rn > 1)""".formatted(tableName, tableName)).update();
            // language=PostgreSQL
            String setter = """
                    update micro_epoxy.%s
                    set __beginVersion__ = :begin,
                        __endVersion__   = :end
                    where __beginVersion__ != :begin
                       or __endVersion__ != :end""".formatted(tableName);
            jdbcClient.sql(setter).param("begin", 0).param("end", Long.MAX_VALUE).update();

            // then add new rows if necessary
            int existingSize = jdbcClient.sql("select count(distinct key) from micro_epoxy." + tableName)
                    .query(Integer.class)
                    .single();
            if (existingSize < tableSize) {
                List<EpoxyRow> rows = new ArrayList<>();
                for (int rowId = existingSize; rowId < tableSize; rowId++) {
                    rows.add(new EpoxyRow(String.valueOf(rowId), 0, Long.MAX_VALUE, rowId, 0));
                }

                // language=PostgreSQL
                namedParameterJdbcTemplate.batchUpdate("""
                        insert into micro_epoxy.%s (__apiaryID__, __beginVersion__, __endVersion__, key, value)
                        values (:__apiaryID__, :__beginVersion__, :__endVersion__, :key, :value)""".formatted(
                        tableName), SqlParameterSourceUtils.createBatch(rows));
            }
        }
    }

    public void doWork(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, int tableSize) {
        EpoxyTxnCallbackV2 callback = genCallbackV2(pgPercentage, branches, readsPerBranch, writesPerBranch, tableSize);

        boolean readOnlyExecuted = false;
        if (writesPerBranch == 0 && epoxyProperties.isReadOnlyOptimized()) {
            // return false if no snapshot is available
            readOnlyExecuted = epoxyTxnTemplate.executeReadOnlyV2(callback);
        }

        if (!readOnlyExecuted) {
            epoxyTxnTemplate.executeV2(callback);
        }
    }

    private EpoxyTxnCallback genCallback(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
            int tableSize) {
        return new EpoxyTxnCallback() {
            private final Set<Integer> usedKeys = new HashSet<>();
            private int currentBranch = 0;
            private boolean colocatedPgBranchDone = false;

            @Override
            protected boolean hasNext() {
                return currentBranch < branches;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                var readSet = makeWorkingSet(readsPerBranch, tableSize, usedKeys);
                var writeSet = makeWorkingSet(writesPerBranch, tableSize, usedKeys);

                boolean callPg = ThreadLocalRandom.current().nextInt(100) < pgPercentage;
                WithBranchResult<Void> branchResult;
                if (callPg && !colocatedPgBranchDone) {
                    MicroPgService.doBranchImpl(currentBranch, readSet, writeSet, jdbcClient);
                    branchResult = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                    colocatedPgBranchDone = true;
                } else {
                    String url = callPg ? "/micro/epoxy/pg/branch" : "/micro/epoxy/mysql/branch";
                    RestClient client = callPg ? pgRestClient : mysqlRestClient;

                    var typeRef = new ParameterizedTypeReference<WithBranchResult<Void>>() {
                    };
                    branchResult = client.post()
                            .uri(url)
                            .body(primaryTxnContext.wrap(
                                    new MicroRootService.BranchRequest(currentBranch, readSet, writeSet)))
                            .retrieve()
                            .body(typeRef);
                    Objects.requireNonNull(branchResult,
                            "Micro benchmark %d-th epoxy branch response body unavailable".formatted(currentBranch));
                }

                currentBranch++;
                return branchResult.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    private EpoxyTxnRoCallback genRoCallback(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
            int tableSize, WithTxnContext.TxnContext latest) {
        return new EpoxyTxnRoCallback(latest) {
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
                        .body(txnContext.wrap(new MicroRootService.BranchRequest(currentBranch, readSet, writeSet)))
                        .retrieve()
                        .body(typeRef);
                Objects.requireNonNull(branchResult,
                        "Micro benchmark %d-th epoxy branch response body unavailable".formatted(currentBranch));

                currentBranch++;
                return branchResult.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    private EpoxyTxnCallbackV2 genCallbackV2(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
            int tableSize) {
        return new EpoxyTxnCallbackV2() {
            private final Set<Integer> usedKeys = new HashSet<>();
            private int currentBranch = 0;
            private boolean colocatedPgBranchDone = false;

            @Override
            protected boolean hasNext() {
                return currentBranch < branches;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                var readSet = makeWorkingSet(readsPerBranch, tableSize, usedKeys);
                var writeSet = makeWorkingSet(writesPerBranch, tableSize, usedKeys);

                boolean callPg = ThreadLocalRandom.current().nextInt(100) < pgPercentage;
                WithBranchResult<Void> branchResult;
                if (callPg && !colocatedPgBranchDone) {
                    MicroPgService.doBranchImpl(currentBranch, readSet, writeSet, jdbcClient);
                    branchResult = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                    colocatedPgBranchDone = true;
                } else {
                    String url = callPg ? "/micro/epoxy/pg/branch" : "/micro/epoxy/mysql/branch";
                    RestClient client = callPg ? pgRestClient : mysqlRestClient;

                    var typeRef = new ParameterizedTypeReference<WithBranchResult<Void>>() {
                    };
                    branchResult = client.post()
                            .uri(url)
                            .body(txnContext.wrap(
                                    new MicroRootService.BranchRequest(currentBranch, readSet, writeSet)))
                            .retrieve()
                            .body(typeRef);
                    Objects.requireNonNull(branchResult,
                            "Micro benchmark %d-th epoxy branch response body unavailable".formatted(currentBranch));
                }

                currentBranch++;
                return branchResult.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    public WithBranchResult<Void> doEpoxyBranch(int tableId, List<Integer> readSet, List<Integer> writeSet,
            WithTxnContext.TxnContext context) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, context, transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            // Do read first
            for (int key : readSet) {
                String sql = "select value from micro_epoxy.micro_" + tableId + " where key=?" +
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
                secondaryTxnContext.upsert(DbType.PG, "micro_epoxy.micro_" + tableId, String.valueOf(key), key,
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
                                  from micro_epoxy.micro_%d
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
