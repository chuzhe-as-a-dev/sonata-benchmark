package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.exception.EpoxyBranchFailureException;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.exception.EpoxyValidationFailureException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallbackWithoutResult;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Nullable;
import javax.sql.DataSource;

@Component
public class EpoxyTxnTemplate extends OutboundService {
    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;

    public EpoxyTxnTemplate(@Qualifier("pgDataSource") DataSource pgDataSource,
            @Qualifier("pgTxManager") PlatformTransactionManager transactionManager) {
        jdbcClient = JdbcClient.create(pgDataSource);
        transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }

    public void execute(EpoxyTxnCallback callback) {
        transactionTemplate.execute(new TransactionCallbackWithoutResult() {

            @Override
            protected void doInTransactionWithoutResult(@Nullable TransactionStatus status) {
                callback.begin(jdbcClient);
                PrimaryTxnContext context = callback.getPrimaryTxnContext();

                try {
                    while (callback.hasNext()) {
                        var result = callback.doNext();

                        context.addWrittenKeys(result.wrapped(), result.branchResult().writtenKeys());
                        if (!result.branchResult().success()) {
                            throw new EpoxyBranchFailureException(context);
                        }
                    }

                    if (!context.validateSecondaries(mysqlRestClient, pgRestClient)) {
                        throw new EpoxyValidationFailureException(context);
                    }
                } catch (UncategorizedSQLException e) {
                    // PG serialization failure
                    if (e.getCause() instanceof PSQLException &&
                        ((PSQLException) e.getCause()).getSQLState().equals("25P02") &&
                        e.getCause().getCause() instanceof PSQLException &&
                        ((PSQLException) e.getCause().getCause()).getSQLState().equals("40001")) {
                        context.rollbackSecondaries(mysqlRestClient, pgRestClient);
                        throw new GlobalTransactionRollbackException(e);
                    }
                } catch (PessimisticLockingFailureException // another form of PG serialization failure
                         | EpoxyBranchFailureException | EpoxyValidationFailureException e) {
                    context.rollbackSecondaries(mysqlRestClient, pgRestClient);
                    throw new GlobalTransactionRollbackException(e);
                } catch (Exception e) {
                    context.rollbackSecondaries(mysqlRestClient, pgRestClient);
                    throw new RuntimeException(e);
                }
            }

        });

        // Transaction failures will cause exceptions, so these would not be executed.
        PrimaryTxnContext context = callback.getPrimaryTxnContext();
        context.commitSecondaries(mysqlRestClient, pgRestClient);
    }

    public void execute(EpoxyTxnRoCallback callback) {
        transactionTemplate.execute(new TransactionCallbackWithoutResult() {

            @Override
            protected void doInTransactionWithoutResult(@Nullable TransactionStatus status) {
                while (callback.hasNext()) {
                    var result = callback.doNext();

                    if (!result.branchResult().success()) {
                        throw new GlobalTransactionRollbackException("A read-only Epoxy transaction failed");
                    }
                }
            }

        });
    }

    public void executeV2(EpoxyTxnCallbackV2 callback) {
        PrimaryTxnContext context = new PrimaryTxnContext(jdbcClient);

        transactionTemplate.execute(new TransactionCallbackWithoutResult() {

            @Override
            protected void doInTransactionWithoutResult(@Nullable TransactionStatus status) {
                callback.setTxnContext(context.getTxc());

                try {
                    while (callback.hasNext()) {
                        var result = callback.doNext();

                        context.addWrittenKeys(result.wrapped(), result.branchResult().writtenKeys());
                        if (!result.branchResult().success()) {
                            throw new EpoxyBranchFailureException(context);
                        }
                    }

                    if (!context.validateSecondaries(mysqlRestClient, pgRestClient)) {
                        throw new EpoxyValidationFailureException(context);
                    }
                } catch (UncategorizedSQLException e) {
                    // PG serialization failure
                    if (e.getCause() instanceof PSQLException &&
                        ((PSQLException) e.getCause()).getSQLState().equals("25P02") &&
                        e.getCause().getCause() instanceof PSQLException &&
                        ((PSQLException) e.getCause().getCause()).getSQLState().equals("40001")) {
                        context.rollbackSecondaries(mysqlRestClient, pgRestClient);
                        throw new GlobalTransactionRollbackException(e);
                    }
                } catch (PessimisticLockingFailureException // another form of PG serialization failure
                         | EpoxyBranchFailureException | EpoxyValidationFailureException e) {
                    context.rollbackSecondaries(mysqlRestClient, pgRestClient);
                    throw new GlobalTransactionRollbackException(e);
                } catch (Exception e) {
                    context.rollbackSecondaries(mysqlRestClient, pgRestClient);
                    throw new RuntimeException(e);
                }
            }

        });

        // Transaction failures will cause exceptions, so these would not be executed.
        context.commitSecondaries(mysqlRestClient, pgRestClient);
    }

    public boolean executeReadOnlyV2(EpoxyTxnCallbackV2 callback) {
        WithTxnContext.TxnContext latest = PrimaryTxnContext.getLatestTransactionContext().get();
        if (latest == null) {
            return false;
        }

        transactionTemplate.execute(new TransactionCallbackWithoutResult() {

            @Override
            protected void doInTransactionWithoutResult(@Nullable TransactionStatus status) {
                callback.setTxnContext(latest);

                while (callback.hasNext()) {
                    var result = callback.doNext();

                    if (!result.branchResult().success()) {
                        throw new GlobalTransactionRollbackException("A read-only Epoxy transaction failed");
                    }
                }
            }

        });

        return true;
    }

}
