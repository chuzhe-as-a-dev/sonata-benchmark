package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.dto.TxnContext;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.dto.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.service.EpoxySecondaryService;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.util.HashSet;
import java.util.List;
import java.util.Map;


@RestController
@RequestMapping("/epoxy/mysql")
public class EpoxyMysqlController {
    private final EpoxySecondaryService secondaryService;

    public EpoxyMysqlController(@Qualifier("mysqlDataSource") DataSource dataSource,
            @Qualifier("mysqlTxManager") PlatformTransactionManager transactionManager) {
        secondaryService = new EpoxySecondaryService(DbType.MySQL, dataSource, transactionManager);
    }

    @PostMapping("/validate")
    public boolean epoxyValidate(@RequestBody WithTxnContext<Map<String, List<String>>> keysWithTxnContext) {
        return secondaryService.doEpoxyValidate(keysWithTxnContext.wrapped(), keysWithTxnContext.txnContext());
    }

    @PostMapping("/commit")
    public void epoxyCommit(@RequestBody WithTxnContext<Map<String, List<String>>> keysWithTxnContext) {
        secondaryService.doEpoxyCommit(keysWithTxnContext.wrapped(), keysWithTxnContext.txnContext());
    }

    @PostMapping("/rollback")
    public void epoxyRollback(@RequestBody WithTxnContext<Map<String, List<String>>> keysWithTxnContext) {
        secondaryService.doEpoxyRollback(keysWithTxnContext.wrapped(), keysWithTxnContext.txnContext());
    }

    @PostMapping("/gc")
    public void epoxyGc(@RequestBody HashSet<TxnContext> contextSet) {
        secondaryService.gc(contextSet);
    }
}
