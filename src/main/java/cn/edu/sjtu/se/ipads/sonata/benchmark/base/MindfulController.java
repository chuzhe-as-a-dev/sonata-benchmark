package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import cn.edu.sjtu.se.ipads.sonata.ticket.TicketSerializationException;
import com.mysql.cj.jdbc.exceptions.MySQLTimeoutException;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.TransactionTimedOutException;

import java.sql.BatchUpdateException;
import java.util.concurrent.Callable;

public class MindfulController {
    public static boolean invoke(Runnable runnable) {
        try {
            runnable.run();
            return true;
        } catch (ItemNotFoundException // Error by TPC-C spec
                 | PessimisticLockingFailureException  // Intra-branch deadlock
                 | CannotCreateTransactionException  // Timeout caused by inter-branch deadlock
                 | TransactionSystemException  // PG prepare time failures
                 | GlobalTransactionAbort // Failure of nested branch
                 | TicketSerializationException // Failure due to ticket methods
                 | QueryTimeoutException  // MySQL timeout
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
        }
    }

    public static <T> T invoke(Callable<T> callable) throws Exception {
        try {
            return callable.call();
        } catch (ItemNotFoundException // Error by TPC-C spec
                 | PessimisticLockingFailureException  // Intra-branch deadlock
                 | CannotCreateTransactionException  // Timeout caused by inter-branch deadlock
                 | TransactionSystemException  // PG prepare time failures
                 | GlobalTransactionAbort // Failure of nested branch
                 | TicketSerializationException // Failure due to ticket methods
                 | QueryTimeoutException  // MySQL timeout
                 | TransactionTimedOutException // MySQL timeout
                e) {
            return null;
        } catch (UncategorizedSQLException e) {
            if (e.getCause() instanceof BatchUpdateException &&
                e.getCause().getCause() instanceof MySQLTimeoutException) {
                return null;
            }
            throw e;
        } catch (DataAccessResourceFailureException e) {
            if (e.getCause() instanceof PSQLException && ((PSQLException) e.getCause()).getSQLState().equals("57014")) {
                // PG timeout, manifested as statement canceled
                return null;
            }
            throw e;
        }
    }
}
