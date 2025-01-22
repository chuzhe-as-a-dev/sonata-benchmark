package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception;

import org.springframework.dao.IncorrectResultSizeDataAccessException;

public class ItemNotFoundException extends IncorrectResultSizeDataAccessException {

    public ItemNotFoundException(int itemId) {
        super("New order transaction line item " + itemId + " not found", 1);
    }

    public ItemNotFoundException(int itemId, Throwable cause) {
        super("New order transaction line item " + itemId + " not found", 1, cause);
    }

}
