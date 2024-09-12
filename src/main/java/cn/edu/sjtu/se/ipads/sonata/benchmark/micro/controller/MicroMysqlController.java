package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.MindfulController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroMysqlEpoxyService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
import cn.edu.sjtu.se.ipads.sonata.epoxy.WithTxnContext;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;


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
    public Map<String, List<String>> epoxyBranch(
            @RequestBody WithTxnContext<MicroRootService.BranchRequest> requestWithTxnContext) {
        return invoke(() -> {
            var req = requestWithTxnContext.wrapped();
            var ctx = requestWithTxnContext.context();
            return mysqlEpoxyService.doEpoxyBranch(req.tableId(), req.readSet(), req.writeSet(), ctx);
        });
    }

    @PostMapping("/epoxy/validate")
    public boolean epoxyValidate(@RequestBody WithTxnContext<Map<String, List<String>>> keysWithTxnContext) {
        return mysqlEpoxyService.doEpoxyValidate(keysWithTxnContext.wrapped(), keysWithTxnContext.context());
    }

    @PostMapping("/epoxy/commit")
    public void epoxyCommit(@RequestBody WithTxnContext<Map<String, List<String>>> keysWithTxnContext) {
        mysqlEpoxyService.doEpoxyCommit(keysWithTxnContext.wrapped(), keysWithTxnContext.context());
    }

    @PostMapping("/epoxy/rollback")
    public void epoxyRollback(@RequestBody WithTxnContext<Map<String, List<String>>> keysWithTxnContext) {
        mysqlEpoxyService.doEpoxyRollback(keysWithTxnContext.wrapped(), keysWithTxnContext.context());
    }
}
