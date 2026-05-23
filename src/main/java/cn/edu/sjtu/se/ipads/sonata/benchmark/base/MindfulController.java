package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.TicketSerializationException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import com.mysql.cj.jdbc.exceptions.MySQLTimeoutException;
import org.apache.seata.core.exception.TmTransactionException;
import org.apache.seata.core.exception.TransactionExceptionCode;
import lombok.extern.slf4j.Slf4j;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.TransactionTimedOutException;

import java.lang.reflect.UndeclaredThrowableException;
import java.sql.BatchUpdateException;
import java.util.Optional;
import java.util.concurrent.Callable;

@Slf4j
public class MindfulController {
    public static boolean invoke(Runnable runnable) {
        try {
            runnable.run();
            return true;
        } catch (ItemNotFoundException // Error by TPC-C spec
                 | PessimisticLockingFailureException  // Intra-branch deadlock
                 | CannotCreateTransactionException  // Timeout caused by inter-branch deadlock
                 | TransactionSystemException  // PG prepare time failures
                 | GlobalTransactionRollbackException // Failure of nested branch
                 | TicketSerializationException // Failure due to ticket methods
                 | QueryTimeoutException  // MySQL timeout (see timeout setting in Config.java if curious)
                 | TransactionTimedOutException // MySQL timeout
                e) {
            return false;
        } catch (UncategorizedSQLException e) {
            if (e.getCause() instanceof BatchUpdateException &&
                e.getCause().getCause() instanceof MySQLTimeoutException) {
                return false;
            }
            throw e;
        } catch (DataAccessResourceFailureException e) {
            if (e.getCause() instanceof PSQLException && ((PSQLException) e.getCause()).getSQLState().equals("57014")) {
                // PG timeout, manifested as statement canceled
                return false;
            }
            throw e;
        } catch (UndeclaredThrowableException e) {
            if (e.getCause() instanceof TmTransactionException &&
                ((TmTransactionException) e.getCause()).getCode() == TransactionExceptionCode.TransactionTimeout) {
                // global transaction timeout detected at client side
                return false;
            }
            throw e;
        } catch (Exception e) {
            log.error("Unexpected exception during invoke(): {}", e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    public static <T> Optional<T> invoke(Callable<T> callable) {
        try {
            return Optional.of(callable.call());
        } catch (ItemNotFoundException // Error by TPC-C spec
                 | PessimisticLockingFailureException  // Intra-branch deadlock
                 | CannotCreateTransactionException  // Timeout caused by inter-branch deadlock
                 | TransactionSystemException  // PG prepare time failures
                 | GlobalTransactionRollbackException // Failure of nested branch
                 | TicketSerializationException // Failure due to ticket methods
                 | QueryTimeoutException  // MySQL timeout
                 | TransactionTimedOutException // MySQL timeout
                e) {
            return Optional.empty();
        } catch (UncategorizedSQLException e) {
            if (e.getCause() instanceof BatchUpdateException &&
                e.getCause().getCause() instanceof MySQLTimeoutException) {
                return Optional.empty();
            }
            throw e;
        } catch (DataAccessResourceFailureException e) {
            if (e.getCause() instanceof PSQLException && ((PSQLException) e.getCause()).getSQLState().equals("57014")) {
                // PG timeout, manifested as statement canceled
                return Optional.empty();
            }
            throw e;
        } catch (UndeclaredThrowableException e) {
            if (e.getCause() instanceof TmTransactionException &&
                ((TmTransactionException) e.getCause()).getCode() == TransactionExceptionCode.TransactionTimeout) {
                // global transaction timeout detected at client side
                return Optional.empty();
            }
            throw e;
        } catch (Exception e) {
            log.error("Unexpected exception during invoke(): {}", e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

}
