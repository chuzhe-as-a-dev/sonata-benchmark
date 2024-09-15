package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.MindfulController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroPgEpoxyService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroPgService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.BranchResult;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithTxnContext;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/micro/pg")
public class MicroPgController extends MindfulController {
    private final MicroPgService pgService;
    private final MicroPgEpoxyService pgEpoxyService;

    public MicroPgController(MicroPgService pgService, MicroPgEpoxyService pgEpoxyService) {
        this.pgService = pgService;
        this.pgEpoxyService = pgEpoxyService;
    }

    @PostMapping("/init")
    public void init(int tables, int tableSize) {
        pgService.init(tables, tableSize);
        pgEpoxyService.init(tables, tableSize);
    }

    @PostMapping("/branch")
    public boolean pgBranch(@RequestBody MicroRootService.BranchRequest request) {
        return invoke(() -> pgService.doBranch(request.tableId(), request.readSet(), request.writeSet()));
    }

    @PostMapping("/unit-of-work-epoxy")
    public boolean epoxyWorkUnit(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
            int tableSize) {
        return invoke(() -> pgEpoxyService.doWork(pgPercentage, branches, readsPerBranch, writesPerBranch, tableSize));
    }

    @PostMapping("/epoxy/branch")
    public BranchResult epoxyBranch(@RequestBody WithTxnContext<MicroRootService.BranchRequest> requestWithTxnContext) {
        var req = requestWithTxnContext.wrapped();
        var ctx = requestWithTxnContext.txnContext();
        return pgEpoxyService.doEpoxyBranch(req.tableId(), req.readSet(), req.writeSet(), ctx);
    }

    @PostMapping("/epoxy/audit")
    public void epoxyAudit() {
        pgEpoxyService.consistencyAudit();
    }
}
