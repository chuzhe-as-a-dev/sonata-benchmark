package cn.edu.sjtu.se.ipads.sonata.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;

@Component
public class EpoxyDelegate extends OutboundService {
    private final JdbcClient jdbcClient;

    public EpoxyDelegate(@Qualifier("pgDataSource") DataSource pgDataSource) {
        this.jdbcClient = JdbcClient.create(pgDataSource);
    }

    @Transactional(value = "pgTxManager", isolation = Isolation.REPEATABLE_READ)
    public PrimaryTxnContext doPgTxnPart(EpoxyTxnTemplate epoxyTxnTemplate) {

        PrimaryTxnContext context = epoxyTxnTemplate.begin(jdbcClient);

        boolean shouldAbort = false;
        while (epoxyTxnTemplate.hasNext()) {
            var result = epoxyTxnTemplate.doNext();

            if (result.getRight() == null) {
                throw new RuntimeException("Epoxy branch response body unavailable.");
            }

            context.addWrittenKeys(result.getLeft(), result.getRight().writtenKeys());
            if (!result.getRight().success()) {
                shouldAbort = true;
                break;
            }
        }

        if (!shouldAbort) {
            var valid = context.validate((keysWithCtx) -> mysqlRestClient.post()
                    .uri("/epoxy/mysql/validate")
                    .body(keysWithCtx)
                    .retrieve()
                    .body(Boolean.class), (keysWithCtx) -> pgRestClient.post()
                    .uri("/epoxy/pg/validate")
                    .body(keysWithCtx)
                    .retrieve()
                    .body(Boolean.class));
            shouldAbort = !valid;
        }

        if (!shouldAbort) {
            return context;
        }

        context.rollback((keysWithCtx) -> mysqlRestClient.post()
                .uri("/epoxy/mysql/rollback")
                .body(keysWithCtx)
                .retrieve()
                .toBodilessEntity(), (keysWithCtx) -> pgRestClient.post()
                .uri("/epoxy/pg/rollback")
                .body(keysWithCtx)
                .retrieve()
                .toBodilessEntity());

        throw new GlobalTransactionAbort();
    }
}
