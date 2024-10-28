package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.MindfulController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.epoxy.MicroEpoxyPgService;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/micro/epoxy/pg")
public class MicroEpoxyPgController extends MindfulController {
    private final MicroEpoxyPgService pgEpoxyService;

    public MicroEpoxyPgController(MicroEpoxyPgService pgEpoxyService) {
        this.pgEpoxyService = pgEpoxyService;
    }

    @PostMapping("/init")
    public void init(int tables, int tableSize, boolean drop) {
        pgEpoxyService.init(tables, tableSize, drop);
    }

    @PostMapping("/unit-of-work")
    public boolean epoxyWorkUnit(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
            int tableSize) {
        try {
            pgEpoxyService.doWork(pgPercentage, branches, readsPerBranch, writesPerBranch, tableSize);
            return true;
        } catch (GlobalTransactionRollbackException ignored) {
            return false;
        }
    }

    @PostMapping("/branch")
    public WithBranchResult<Void> epoxyBranch(
            @RequestBody WithTxnContext<MicroRootService.BranchRequest> requestWithTxnContext) {
        var req = requestWithTxnContext.wrapped();
        var ctx = requestWithTxnContext.txnContext();
        return pgEpoxyService.doEpoxyBranch(req.tableId(), req.readSet(), req.writeSet(), ctx);
    }

    @PostMapping("/audit")
    public void epoxyAudit() {
        pgEpoxyService.consistencyAudit();
    }
}
