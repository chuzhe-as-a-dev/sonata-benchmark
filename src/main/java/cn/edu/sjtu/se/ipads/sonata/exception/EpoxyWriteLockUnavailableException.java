package cn.edu.sjtu.se.ipads.sonata.exception;

import org.springframework.dao.CannotAcquireLockException;

public class EpoxyWriteLockUnavailableException extends CannotAcquireLockException {

    public EpoxyWriteLockUnavailableException(String msg) {
        super(msg);
    }
}
