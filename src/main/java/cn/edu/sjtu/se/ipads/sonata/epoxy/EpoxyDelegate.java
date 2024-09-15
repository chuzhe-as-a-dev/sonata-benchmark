package cn.edu.sjtu.se.ipads.sonata.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.epoxy.exception.EpoxyBranchFailureException;
import cn.edu.sjtu.se.ipads.sonata.epoxy.exception.EpoxyValidationFailureException;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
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

        try {
            while (epoxyTxnTemplate.hasNext()) {
                var result = epoxyTxnTemplate.doNext();

                context.addWrittenKeys(result.getLeft(), result.getRight().writtenKeys());
                if (!result.getRight().success()) {
                    throw new EpoxyBranchFailureException(context);
                }
            }

            if (!context.validateSecondaries(mysqlRestClient, pgRestClient)) {
                throw new EpoxyValidationFailureException(context);
            }

            return context;
        } catch (EpoxyBranchFailureException | EpoxyValidationFailureException e) {
            context.rollbackSecondaries(mysqlRestClient, pgRestClient);
            throw new GlobalTransactionRollbackException(e);
        }

    }
}
