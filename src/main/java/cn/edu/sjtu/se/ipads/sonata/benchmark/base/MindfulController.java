package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import cn.edu.sjtu.se.ipads.sonata.ticket.TicketSerializationException;
import com.mysql.cj.jdbc.exceptions.MySQLTimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.postgresql.util.PSQLException;
import org.slf4j.Logger;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.TransactionTimedOutException;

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
//            log(e);
            return false;
        } catch (UncategorizedSQLException e) {
            if (e.getCause() instanceof BatchUpdateException &&
                e.getCause().getCause() instanceof MySQLTimeoutException) {
//                log(e);
                return false;
            }
            throw e;
        } catch (DataAccessResourceFailureException e) {
            if (e.getCause() instanceof PSQLException && ((PSQLException) e.getCause()).getSQLState().equals("57014")) {
                // PG timeout, manifested as statement canceled
//                log(e);
                return false;
            }
            throw e;
        }
    }

    public static <T> Optional<T> invoke(Callable<T> callable) throws Exception {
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
//            log(e);
            return Optional.empty();
        } catch (UncategorizedSQLException e) {
            if (e.getCause() instanceof BatchUpdateException &&
                e.getCause().getCause() instanceof MySQLTimeoutException) {
//                log(e);
                return Optional.empty();
            }
            throw e;
        } catch (DataAccessResourceFailureException e) {
            if (e.getCause() instanceof PSQLException && ((PSQLException) e.getCause()).getSQLState().equals("57014")) {
                // PG timeout, manifested as statement canceled
//                log(e);
                return Optional.empty();
            }
            throw e;
        }
    }

    public static void log(Exception e) {
        log(e, log);
    }

    public static void log(Exception e, Logger logger) {
        StringBuilder builder = new StringBuilder();
        builder.append(e.getClass().getName());
        builder.append(": ");
        builder.append(e.getMessage());
        if (e.getCause() != null) {
            builder.append("\n");
            builder.append(e.getCause().getClass().getName());
            builder.append(": ");
            builder.append(e.getCause().getMessage());
        }

        logger.info(builder.toString());
    }
}
