package cn.edu.sjtu.se.ipads.sonata.epoxy.exception;

import org.springframework.dao.CannotAcquireLockException;

public class EpoxyWriteLockUnavailableException extends CannotAcquireLockException {
    public EpoxyWriteLockUnavailableException(String msg) {
        super(msg);
    }
}
