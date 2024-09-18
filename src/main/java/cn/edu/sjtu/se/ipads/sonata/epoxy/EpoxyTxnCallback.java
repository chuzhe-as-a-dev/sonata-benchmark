package cn.edu.sjtu.se.ipads.sonata.epoxy;

import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import org.springframework.jdbc.core.simple.JdbcClient;

abstract public class EpoxyTxnCallback {
    protected PrimaryTxnContext primaryTxnContext;

    public PrimaryTxnContext begin(JdbcClient jdbcClient) {
        primaryTxnContext = new PrimaryTxnContext(jdbcClient);
        return primaryTxnContext;
    }

    abstract protected boolean hasNext();

    abstract protected WithBranchResult<DbType> doNext(JdbcClient jdbcClient) throws Exception;
}
