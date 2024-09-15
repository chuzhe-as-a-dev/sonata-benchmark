package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.MindfulController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroMysqlEpoxyService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.BranchResult;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithTxnContext;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/micro/mysql")
public class MicroMysqlController extends MindfulController {
    private final MicroMysqlService mysqlService;
    private final MicroMysqlEpoxyService mysqlEpoxyService;

    public MicroMysqlController(MicroMysqlService mysqlService, MicroMysqlEpoxyService mysqlEpoxyService) {
        this.mysqlService = mysqlService;
        this.mysqlEpoxyService = mysqlEpoxyService;
    }

    @PostMapping("/init")
    public void init(int tables, int tableSize) {
        mysqlService.init(tables, tableSize);
        mysqlEpoxyService.init(tables, tableSize);
    }

    @PostMapping("/branch")
    public boolean branch(@RequestBody MicroRootService.BranchRequest request) {
        return invoke(() -> mysqlService.doBranch(request.tableId(), request.readSet(), request.writeSet()));
    }

    @PostMapping("/epoxy/branch")
    public BranchResult epoxyBranch(@RequestBody WithTxnContext<MicroRootService.BranchRequest> requestWithTxnContext) {
        var req = requestWithTxnContext.wrapped();
        var ctx = requestWithTxnContext.txnContext();
        return mysqlEpoxyService.doEpoxyBranch(req.tableId(), req.readSet(), req.writeSet(), ctx);
    }

    @PostMapping("/epoxy/audit")
    public void epoxyAudit() {
        mysqlEpoxyService.consistencyAudit();
    }
}
