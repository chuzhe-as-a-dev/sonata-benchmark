package cn.edu.sjtu.se.ipads.sonata.exception;

import org.springframework.transaction.TransactionException;

public class GlobalTransactionRollbackException extends TransactionException {

    public GlobalTransactionRollbackException() {
        super("Global transaction aborted.");
    }

    public GlobalTransactionRollbackException(Throwable cause) {
        super("Global transaction aborted.", cause);
    }


    public GlobalTransactionRollbackException(String message) {
        super(message);
    }

    public GlobalTransactionRollbackException(String msg, Throwable cause) {
        super(msg, cause);
    }
}
