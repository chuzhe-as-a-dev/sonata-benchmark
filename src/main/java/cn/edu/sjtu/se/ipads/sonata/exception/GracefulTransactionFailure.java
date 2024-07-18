package cn.edu.sjtu.se.ipads.sonata.exception;

import org.springframework.transaction.TransactionException;

public class GracefulTransactionFailure extends TransactionException {
    public GracefulTransactionFailure(String msg) {
        super(msg);
    }
}
