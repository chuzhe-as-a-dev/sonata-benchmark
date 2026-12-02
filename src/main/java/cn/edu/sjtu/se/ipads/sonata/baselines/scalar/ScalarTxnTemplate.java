package cn.edu.sjtu.se.ipads.sonata.baselines.scalar;


import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbCommitFailureException;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbPrepareFailureException;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbUserAbortException;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbValidateFailureException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import com.scalar.db.api.TwoPhaseCommitTransaction;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

public class ScalarTxnTemplate extends OutboundService {

    private final DbType coordinatorType;
    protected final TwoPhaseCommitTransactionManager manager;

    protected ScalarTxnTemplate(DbType coordinatorType, TwoPhaseCommitTransactionManager manager) {
        this.coordinatorType = coordinatorType;
        this.manager = manager;
    }

    public void execute(Callback callback) throws TransactionException, ScalarDbCommitFailureException {
        TwoPhaseCommitTransaction transaction = null;
        Set<DbType> dbTouched = new HashSet<>();
        try {
            // Start a two-phase commit interface transaction
            transaction = manager.start();

            while (callback.hasNext()) {
                DbType type = callback.nextDb();
                dbTouched.add(type);
                callback.doNext(transaction.getId());
            }

            // Prepare the transaction
            if (!dbTouched.contains(coordinatorType)) {
                try {
                    transaction.prepare();
                } catch (TransactionException e) {
                    throw new ScalarDbPrepareFailureException(e);
                }
            }
            if (!prepareEndpoints(dbTouched, transaction.getId())) {
                throw new ScalarDbPrepareFailureException();
            }

            // Validate the transaction. Depending on the concurrency control protocol, you need to call
            // validate(). Currently, you need to call it when you use the Consensus Commit transaction
            // manager and EXTRA_READ serializable strategy in SERIALIZABLE isolation level. In other
            // cases, validate() does nothing.
            if (!dbTouched.contains(coordinatorType)) {
                try {
                    transaction.validate();
                } catch (TransactionException e) {
                    throw new ScalarDbValidateFailureException(e);
                }
            }
            if (!validateEndpoints(dbTouched, transaction.getId())) {
                throw new ScalarDbValidateFailureException();
            }

            // Commit the transaction. If any of services succeed in committing the transaction, you can
            // consider the transaction as committed.
            boolean coordinatorCommitted = false;
            if (!dbTouched.contains(coordinatorType)) {
                try {
                    transaction.commit();
                    coordinatorCommitted = true;
                } catch (TransactionException ignored) {
                }
            }
            boolean someEndpointCommitted = commitEndpoints(dbTouched, transaction.getId());
            if (!coordinatorCommitted && !someEndpointCommitted) {
                throw new ScalarDbCommitFailureException();
            }

        } catch (ScalarDbUserAbortException e) {
            if (!dbTouched.contains(coordinatorType)) {
                transaction.rollback();
            }
            rollbackEndpoints(dbTouched, transaction.getId());
            throw new GlobalTransactionRollbackException(e.outcome(), e);
        } catch (ScalarDbPrepareFailureException | ScalarDbValidateFailureException e) {
            if (!dbTouched.contains(coordinatorType)) {
                transaction.rollback();
            }
            rollbackEndpoints(dbTouched, transaction.getId());
            throw new GlobalTransactionRollbackException(e);
        } catch (ScalarDbCommitFailureException e) {
            if (!dbTouched.contains(coordinatorType)) {
                transaction.rollback();
            }
            rollbackEndpoints(dbTouched, transaction.getId());
            throw e;
        }
    }

    private boolean prepareEndpoints(Set<DbType> dbTypesTouched, String txnId) {
        boolean allOk = true;

        for (DbType dbType : dbTypesTouched) {
            Boolean ok;
            if (dbType == DbType.MySQL) {
                ok = mysqlRestClient.post().uri("/scalar/mysql/prepare").body(txnId).retrieve().body(Boolean.class);
            } else {
                ok = pgRestClient.post().uri("/scalar/pg/prepare").body(txnId).retrieve().body(Boolean.class);
            }
            Objects.requireNonNull(ok, "ScalarDB MySQL endpoint prepare failed");
            allOk &= ok;
        }

        return allOk;
    }

    private boolean validateEndpoints(Set<DbType> dbTouched, String txnId) {
        boolean allOk = true;

        for (DbType db : dbTouched) {
            Boolean ok;
            if (db == DbType.MySQL) {
                ok = mysqlRestClient.post().uri("/scalar/mysql/validate").body(txnId).retrieve().body(Boolean.class);
            } else {
                ok = pgRestClient.post().uri("/scalar/pg/validate").body(txnId).retrieve().body(Boolean.class);
            }
            Objects.requireNonNull(ok, "ScalarDB MySQL endpoint validate failed");
            allOk &= ok;
        }

        return allOk;
    }

    private boolean commitEndpoints(Set<DbType> dbTouched, String txnId) {
        boolean anyOk = false;

        for (DbType db : dbTouched) {
            Boolean ok;
            if (db == DbType.MySQL) {
                ok = mysqlRestClient.post().uri("/scalar/mysql/commit").body(txnId).retrieve().body(Boolean.class);
            } else {
                ok = pgRestClient.post().uri("/scalar/pg/commit").body(txnId).retrieve().body(Boolean.class);
            }
            Objects.requireNonNull(ok, "ScalarDB MySQL endpoint commit failed");
            anyOk |= ok;
        }

        return anyOk;
    }

    private boolean rollbackEndpoints(Set<DbType> dbTouched, String txnId) {
        boolean allOk = true;

        for (DbType db : dbTouched) {
            Boolean ok;
            if (db == DbType.MySQL) {
                ok = mysqlRestClient.post().uri("/scalar/mysql/rollback").body(txnId).retrieve().body(Boolean.class);
            } else {
                ok = pgRestClient.post().uri("/scalar/pg/rollback").body(txnId).retrieve().body(Boolean.class);
            }
            Objects.requireNonNull(ok, "ScalarDB MySQL endpoint rollback failed");
            allOk &= ok;
        }

        return allOk;
    }

    public interface Callback {
        boolean hasNext();

        DbType nextDb();

        void doNext(String txnId) throws ScalarDbUserAbortException;
    }

    @Component
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(
            cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
    public static final class Mysql extends ScalarTxnTemplate {
        public Mysql(@Qualifier("mysqlScalar2pcManager") TwoPhaseCommitTransactionManager manager) {
            super(DbType.MySQL, manager);
        }
    }

    @Component
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(
            cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
    public static final class Pg extends ScalarTxnTemplate {
        public Pg(@Qualifier("pgScalar2pcManager") TwoPhaseCommitTransactionManager manager) {
            super(DbType.PG, manager);
        }
    }
}
