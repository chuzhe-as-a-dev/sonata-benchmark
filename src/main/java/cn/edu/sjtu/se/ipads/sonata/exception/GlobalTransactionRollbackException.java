package cn.edu.sjtu.se.ipads.sonata.exception;

import org.springframework.transaction.TransactionException;

public class GlobalTransactionRollbackException extends TransactionException {

    public GlobalTransactionRollbackException(Throwable cause) {
        super("Global transaction aborted.", cause);
    }

    public GlobalTransactionRollbackException(String message) {
        super(message);
    }

}
