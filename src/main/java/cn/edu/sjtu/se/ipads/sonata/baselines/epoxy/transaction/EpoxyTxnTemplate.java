package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.exception.EpoxyBranchFailureException;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.exception.EpoxyValidationFailureException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import org.apache.commons.lang3.mutable.MutableObject;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

@Component
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
public class EpoxyTxnTemplate extends OutboundService {
    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;

    public EpoxyTxnTemplate(@Qualifier("pgDataSource") DataSource pgDataSource,
            @Qualifier("pgTxManager") PlatformTransactionManager transactionManager) {
        jdbcClient = JdbcClient.create(pgDataSource);
        transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }

    public void executeV2(EpoxyTxnCallbackV2 callback) {
        // Context must be created inside the txn, but live beyond txn commit for committing secondaries, so we use
        // a wrapper to make Java's lambda happy.
        MutableObject<PrimaryTxnContext> contextRef = new MutableObject<>();

        transactionTemplate.execute(status -> {
            PrimaryTxnContext context = new PrimaryTxnContext(jdbcClient);
            contextRef.setValue(context);
            callback.setTxnContext(context.getTxc());

            try {
                while (callback.hasNext()) {
                    var result = callback.doNext();

                    context.addWrittenKeys(result.wrapped(), result.branchResult().writtenKeys());
                    if (!result.branchResult().success()) {
                        throw new EpoxyBranchFailureException(context, result.branchResult().outcome());
                    }
                }

                if (!context.validateSecondaries(mysqlRestClient, pgRestClient)) {
                    throw new EpoxyValidationFailureException(context);
                }
            } catch (UncategorizedSQLException e) {
                context.rollbackSecondaries(mysqlRestClient, pgRestClient);
                // PG serialization failure
                if (e.getCause() instanceof PSQLException &&
                    ((PSQLException) e.getCause()).getSQLState().equals("25P02") &&
                    e.getCause().getCause() instanceof PSQLException &&
                    ((PSQLException) e.getCause().getCause()).getSQLState().equals("40001")) {
                    throw new GlobalTransactionRollbackException(e);
                }
                throw e;
            } catch (EpoxyBranchFailureException e) {
                context.rollbackSecondaries(mysqlRestClient, pgRestClient);
                throw new GlobalTransactionRollbackException(e.outcome(), e);
            } catch (PessimisticLockingFailureException // another form of PG serialization failure
                     | EpoxyValidationFailureException e) {
                context.rollbackSecondaries(mysqlRestClient, pgRestClient);
                throw new GlobalTransactionRollbackException(e);
            } catch (Exception e) {
                context.rollbackSecondaries(mysqlRestClient, pgRestClient);
                throw new RuntimeException(e);
            }
            return null;
        });

        // Transaction failures will cause exceptions, so these would not be executed.
        contextRef.getValue().commitSecondaries(mysqlRestClient, pgRestClient);
    }

    public boolean executeReadOnlyV2(EpoxyTxnCallbackV2 callback) {
        WithTxnContext.TxnContext latest = PrimaryTxnContext.getLatestTransactionContext().get();
        if (latest == null) {
            return false;
        }
        callback.setTxnContext(latest);

        transactionTemplate.execute(status -> {
            while (callback.hasNext()) {
                var result = callback.doNext();

                if (!result.branchResult().success()) {
                    throw new GlobalTransactionRollbackException("A read-only Epoxy transaction failed");
                }
            }
            return null;
        });

        return true;
    }

}
