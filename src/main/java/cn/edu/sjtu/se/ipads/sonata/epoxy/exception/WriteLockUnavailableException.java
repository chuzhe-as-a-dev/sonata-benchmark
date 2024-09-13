package cn.edu.sjtu.se.ipads.sonata.epoxy.exception;

import org.springframework.dao.CannotAcquireLockException;

public class WriteLockUnavailableException extends CannotAcquireLockException {
    public WriteLockUnavailableException(String msg) {
        super(msg);
    }
}
