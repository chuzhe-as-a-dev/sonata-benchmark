package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.service.EpoxyPrimaryService;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithTxnContext;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;


@RestController
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
@RequestMapping("/epoxy/pg")
public class EpoxyPgController {
    private final EpoxyPrimaryService primaryService;

    public EpoxyPgController(EpoxyPrimaryService primaryService) {
        this.primaryService = primaryService;
    }

    @PostMapping("/validate")
    public boolean epoxyValidate(@RequestBody WithTxnContext<Map<String, List<String>>> keysWithTxnContext) {
        return primaryService.doEpoxyValidate(keysWithTxnContext.wrapped(), keysWithTxnContext.txnContext());
    }

    @PostMapping("/commit")
    public void epoxyCommit(@RequestBody WithTxnContext<Map<String, List<String>>> keysWithTxnContext) {
        primaryService.doEpoxyCommit(keysWithTxnContext.wrapped(), keysWithTxnContext.txnContext());
    }

    @PostMapping("/rollback")
    public void epoxyRollback(@RequestBody WithTxnContext<Map<String, List<String>>> keysWithTxnContext) {
        primaryService.doEpoxyRollback(keysWithTxnContext.wrapped(), keysWithTxnContext.txnContext());
    }

    @PostMapping("/enable-gc")
    public void epoxyEnableGc() {
        primaryService.enableGc();
    }

    @PostMapping("/disable-gc")
    public void epoxyDisableGc() throws InterruptedException {
        primaryService.disableGc();
    }
}
