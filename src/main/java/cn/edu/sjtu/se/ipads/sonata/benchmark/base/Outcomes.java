package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.TicketSerializationException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.exception.BranchFailureException;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import org.apache.seata.core.exception.TmTransactionException;
import org.apache.seata.core.exception.TransactionExceptionCode;
import lombok.extern.slf4j.Slf4j;
import org.postgresql.util.PSQLException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.lang.reflect.UndeclaredThrowableException;
import java.sql.SQLException;
import java.util.concurrent.Callable;

// Concludes an attempt from the work's return or from the failure it throws, which the rules below classify
@Slf4j
public final class Outcomes {
    private Outcomes() {
    }

    public static AttemptOutcome conclude(Work work) {
        return conclude(() -> {
            work.run();
            return null;
        }).outcome();
    }

    public static <T> AttemptResult<T> conclude(Callable<T> callable) {
        try {
            return new AttemptResult<>(AttemptOutcome.SUCCESS, callable.call());
        } catch (RuntimeException e) {
            AttemptOutcome outcome = classify(e);
            if (outcome == null) {
                throw e;
            }
            return failedAttempt(outcome);
        } catch (Exception e) {
            log.error("Unexpected exception during conclude(): {}", e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    // Returns null for a failure that no outcome covers
    public static AttemptOutcome classify(RuntimeException e) {
        if (e instanceof GlobalTransactionRollbackException rollbackException) {
            // Failure of nested branch; its outcome has already been classified.
            return rollbackException.outcome();
        }
        if (isRetryable(e)) {
            return AttemptOutcome.RETRYABLE_FAILURE;
        }
        if (isIndeterminate(e)) {
            return AttemptOutcome.INDETERMINATE_OUTCOME;
        }
        if (isExpected(e)) {
            return AttemptOutcome.EXPECTED_FAILURE;
        }
        return null;
    }

    private static boolean isRetryable(RuntimeException e) {
        return isBranchFailure(e)
                || isConflictOrTimeoutBySpring(e)
                || isPgConflictOrTimeoutByDriver(e) || isMysqlNowaitConflictByDriver(e)
                || isTicketConflict(e) || isGlobalTransactionTimeout(e) || isPeerUnresponsive(e);
    }

    // The TM's commit found no global transaction, which may have been rolled back
    private static boolean isIndeterminate(RuntimeException e) {
        return tmFailureCode(e) == TransactionExceptionCode.CommitHeuristic;
    }

    private static boolean isExpected(RuntimeException e) {
        return e instanceof ItemNotFoundException; // Error by TPC-C spec
    }

    // A remote branch reported its failure, directly or wrapped by the caller
    private static boolean isBranchFailure(RuntimeException e) {
        return e instanceof BranchFailureException || e.getCause() instanceof BranchFailureException;
    }

    // Spring translated the failure into one of its categories, each a lock conflict or a timeout
    private static boolean isConflictOrTimeoutBySpring(RuntimeException e) {
        return e instanceof PessimisticLockingFailureException // Intra-branch deadlock
                || e instanceof CannotCreateTransactionException // Timeout caused by inter-branch deadlock
                || e instanceof TransactionSystemException; // PG prepare time failures
    }

    // Only the PG driver's SQL state beneath Spring's tells: lock_not_available
    private static boolean isPgConflictOrTimeoutByDriver(RuntimeException e) {
        return e instanceof UncategorizedSQLException && e.getCause() instanceof PSQLException pgException
                && "55P03".equals(pgException.getSQLState());
    }

    // Only the MySQL driver's error code beneath Spring's tells: ER_LOCK_NOWAIT
    private static boolean isMysqlNowaitConflictByDriver(RuntimeException e) {
        return e instanceof UncategorizedSQLException && e.getCause() instanceof SQLException mysqlException
                && mysqlException.getErrorCode() == 3572;
    }

    private static boolean isTicketConflict(RuntimeException e) {
        return e instanceof TicketSerializationException; // Failure due to ticket methods
    }

    // The TC timed the global transaction out before the TM committed it
    private static boolean isGlobalTransactionTimeout(RuntimeException e) {
        return tmFailureCode(e) == TransactionExceptionCode.TransactionTimeout;
    }

    // The code of a TM failure, which the @GlobalTransactional proxy rethrows as undeclared
    private static TransactionExceptionCode tmFailureCode(RuntimeException e) {
        return e instanceof UndeclaredThrowableException && e.getCause() instanceof TmTransactionException tm
                ? tm.getCode()
                : null;
    }

    // The peer was unreachable, went away before or while answering, or answered nothing within the response timeout
    public static boolean isPeerUnresponsive(RuntimeException e) {
        // An unreadable answer, by contrast, has no IOException as its cause
        return e instanceof ResourceAccessException
                || (e instanceof RestClientException && e.getCause() instanceof IOException);
    }

    private static <T> AttemptResult<T> failedAttempt(AttemptOutcome outcome) {
        return new AttemptResult<>(outcome, null);
    }

    @FunctionalInterface
    public interface Work {
        void run() throws Exception;
    }
}
