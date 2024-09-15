package cn.edu.sjtu.se.ipads.sonata.exception;

import org.springframework.transaction.TransactionException;

public class BranchFailureException extends TransactionException {
    public BranchFailureException(String message) {
        super(message);
    }
}
