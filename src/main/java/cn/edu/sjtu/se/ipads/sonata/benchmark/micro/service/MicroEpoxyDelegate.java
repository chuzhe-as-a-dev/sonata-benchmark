package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.epoxy.PgTxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import javax.sql.DataSource;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService.makeWorkingSet;

// This is to avoid calling @Transactional methods from the same class. We just don't bother to learn to use
// TransactionTemplate.
@Slf4j
@Component
public class MicroEpoxyDelegate extends OutboundService {
    private final JdbcClient jdbcClient;

    public MicroEpoxyDelegate(@Qualifier("pgDataSource") DataSource pgDataSource) {
        this.jdbcClient = JdbcClient.create(pgDataSource);
    }

    @Transactional(value = "pgTxManager", isolation = Isolation.REPEATABLE_READ)
    public PgTxnContext pgTxnPart(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
                                  int tableSize) {

        PgTxnContext pgTxnContext = new PgTxnContext(jdbcClient);

        ThreadLocalRandom random = ThreadLocalRandom.current();
        Set<Integer> usedKeys = new HashSet<>();

        for (int i = 0; i < branches; i++) {
            var readSet = makeWorkingSet(readsPerBranch, tableSize, usedKeys);
            var writeSet = makeWorkingSet(writesPerBranch, tableSize, usedKeys);

            boolean callPg = random.nextInt(100) < pgPercentage;
            String url = callPg ? "/micro/pg/epoxy/branch" : "/micro/mysql/epoxy/branch";
            RestClient client = callPg ? pgRestClient : mysqlRestClient;

            try {
                var typeRef = new ParameterizedTypeReference<Map<String, List<String>>>() {
                };
                var keys = client.post()
                        .uri(url)
                        .body(new WithTxnContext<>(pgTxnContext.getTxc(),
                                new MicroRootService.BranchRequest(i, readSet, writeSet)))
                        .retrieve()
                        .body(typeRef);
                if (keys == null) {
                    throw new GlobalTransactionAbort();
                }

                pgTxnContext.addWrittenKeys(callPg ? "pg" : "mysql", keys);
            } catch (RestClientResponseException e) {
                log.error("{}-th branch request ({}) failed in an unknown manner", i, callPg ? "PostgreSQL" : "MySQL");
                throw e;
            }
        }

        try {
            pgTxnContext.validate((keysWithCtx) -> mysqlRestClient.post()
                    .uri("/micro/mysql/epoxy/validate")
                    .body(keysWithCtx)
                    .retrieve()
                    .body(Boolean.class), (keysWithCtx) -> pgRestClient.post()
                    .uri("/micro/pg/epoxy/validate")
                    .body(keysWithCtx)
                    .retrieve()
                    .body(Boolean.class));
        } catch (GlobalTransactionAbort e) {
            pgTxnContext.rollback((keysWithCtx) -> mysqlRestClient.post()
                    .uri("/micro/mysql/epoxy/rollback")
                    .body(keysWithCtx)
                    .retrieve()
                    .toBodilessEntity(), (keysWithCtx) -> pgRestClient.post()
                    .uri("/micro/pg/epoxy/rollback")
                    .body(keysWithCtx)
                    .retrieve()
                    .toBodilessEntity());
            throw e;
        }

        return pgTxnContext;

    }
}
