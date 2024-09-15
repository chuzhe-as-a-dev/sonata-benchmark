package cn.edu.sjtu.se.ipads.sonata.exception;

import org.springframework.transaction.TransactionException;

public class UserAbortException extends TransactionException {

    public UserAbortException(String msg) {
        super(msg);
    }

    public UserAbortException(String msg, Throwable cause) {
        super(msg, cause);
    }

}
