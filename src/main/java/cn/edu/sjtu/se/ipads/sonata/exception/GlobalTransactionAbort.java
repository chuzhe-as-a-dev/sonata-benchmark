package cn.edu.sjtu.se.ipads.sonata.exception;

import org.springframework.transaction.TransactionException;

public class GlobalTransactionAbort extends TransactionException {
    public GlobalTransactionAbort() {
        super("Global transaction aborted.");
    }

    public GlobalTransactionAbort(String message) {
        super(message);
    }
}
