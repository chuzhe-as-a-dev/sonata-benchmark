package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.dto.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import lombok.Getter;
import org.springframework.jdbc.core.simple.JdbcClient;

abstract public class EpoxyTxnCallback {
    @Getter
    protected PrimaryTxnContext primaryTxnContext;

    public void begin(JdbcClient jdbcClient) {
        primaryTxnContext = new PrimaryTxnContext(jdbcClient);
    }

    abstract protected boolean hasNext();

    abstract protected WithBranchResult<DbType> doNext() throws Exception;
}
