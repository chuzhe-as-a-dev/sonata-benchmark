package cn.edu.sjtu.se.ipads.sonata.epoxy.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.TxnContext;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class EpoxySecondaryService extends OutboundService {
    protected final JdbcClient jdbcClient;
    protected final DbType dbType;

    public EpoxySecondaryService(DataSource dataSource, DbType dbType) {
        this.jdbcClient = JdbcClient.create(dataSource);
        this.dbType = dbType;
    }

    public boolean doEpoxyValidate(Map<String, List<String>> writtenKeys, TxnContext context) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, context);
        return secondaryTxnContext.validate(dbType, writtenKeys);
    }

    public void doEpoxyCommit(Map<String, List<String>> writtenKeys, TxnContext context) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, context);
        secondaryTxnContext.commit(dbType, writtenKeys);
    }

    public void doEpoxyRollback(Map<String, List<String>> writtenKeys, TxnContext context) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, context);
        secondaryTxnContext.rollback(dbType, writtenKeys);
    }

    public void gc(Set<TxnContext> activeTransactions) {
        SecondaryTxnContext.gc(dbType, activeTransactions, jdbcClient);
    }
}
