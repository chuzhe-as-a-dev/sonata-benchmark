package cn.edu.sjtu.se.ipads.sonata.epoxy;

import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import org.apache.commons.lang3.tuple.Pair;
import org.springframework.jdbc.core.simple.JdbcClient;

abstract public class EpoxyTxnTemplate {
    protected PrimaryTxnContext primaryTxnContext;

    public PrimaryTxnContext begin(JdbcClient jdbcClient) {
        primaryTxnContext = new PrimaryTxnContext(jdbcClient);
        return primaryTxnContext;
    }

    abstract protected boolean hasNext();

    abstract protected Pair<DbType, WithBranchResult.Result> doNext();
}
