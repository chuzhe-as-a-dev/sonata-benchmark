package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.BranchRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.MicroWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.epoxy.MicroEpoxyPgService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.base.Outcomes.conclude;


@RestController
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
@RequestMapping("/micro/epoxy/pg")
public class MicroEpoxyPgController {
    private final MicroEpoxyPgService pgEpoxyService;

    public MicroEpoxyPgController(MicroEpoxyPgService pgEpoxyService) {
        this.pgEpoxyService = pgEpoxyService;
    }

    @PostMapping("/control/init")
    public void init(int tables, int tableSize, boolean drop) {
        pgEpoxyService.init(tables, tableSize, drop);
    }

    @PostMapping("/entries")
    public AttemptOutcome epoxyWorkUnit(@RequestBody MicroWorkRequest request) {
        return conclude(() -> pgEpoxyService.doWork(request));
    }

    @PostMapping("/branches")
    public WithBranchResult<Void> epoxyBranch(@RequestBody WithTxnContext<BranchRequest> requestWithTxnContext) {
        var req = requestWithTxnContext.wrapped();
        var ctx = requestWithTxnContext.txnContext();
        return pgEpoxyService.doEpoxyBranch(req.tableId(), req.readSet(), req.writeSet(), ctx);
    }

    @PostMapping("/control/audit")
    public void epoxyAudit() {
        pgEpoxyService.consistencyAudit();
    }
}
