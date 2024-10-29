package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.service;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class EpoxySecondaryService extends OutboundService {
    protected final DbType dbType;
    protected final JdbcClient jdbcClient;
    private final PlatformTransactionManager transactionManager;

    public EpoxySecondaryService(DbType dbType, DataSource dataSource, PlatformTransactionManager transactionManager) {
        this.dbType = dbType;
        this.jdbcClient = JdbcClient.create(dataSource);
        this.transactionManager = transactionManager;
    }

    public boolean doEpoxyValidate(Map<String, List<String>> writtenKeys, WithTxnContext.TxnContext context) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, context, transactionManager);
        return secondaryTxnContext.validate(dbType, writtenKeys);
    }

    public void doEpoxyCommit(Map<String, List<String>> writtenKeys, WithTxnContext.TxnContext context) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, context, transactionManager);
        secondaryTxnContext.commit(dbType, writtenKeys);
    }

    public void doEpoxyRollback(Map<String, List<String>> writtenKeys, WithTxnContext.TxnContext context) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, context, transactionManager);
        secondaryTxnContext.rollback(dbType, writtenKeys);
    }

    public void gc(Set<WithTxnContext.TxnContext> activeTransactions) {
        SecondaryTxnContext.gc(dbType, activeTransactions, jdbcClient);
    }
}
