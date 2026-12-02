package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.BranchRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.epoxy.MicroEpoxyMysqlService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
@RequestMapping("/micro/epoxy/mysql")
public class MicroEpoxyMysqlController {
    private final MicroEpoxyMysqlService mysqlEpoxyService;

    public MicroEpoxyMysqlController(MicroEpoxyMysqlService mysqlEpoxyService) {
        this.mysqlEpoxyService = mysqlEpoxyService;
    }

    @PostMapping("/control/init")
    public void init(int tables, int tableSize, boolean drop) {
        mysqlEpoxyService.init(tables, tableSize, drop);
    }

    @PostMapping("/branches")
    public WithBranchResult<Void> epoxyBranch(
            @RequestBody WithTxnContext<BranchRequest> requestWithTxnContext) {
        var req = requestWithTxnContext.wrapped();
        var ctx = requestWithTxnContext.txnContext();
        return mysqlEpoxyService.doEpoxyBranch(req.tableId(), req.readSet(), req.writeSet(), ctx);
    }

    @PostMapping("/control/audit")
    public void epoxyAudit() {
        mysqlEpoxyService.consistencyAudit();
    }
}
