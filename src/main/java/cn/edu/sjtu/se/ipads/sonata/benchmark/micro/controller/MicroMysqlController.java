package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.MindfulController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/micro/mysql")
public class MicroMysqlController extends MindfulController {
    private final MicroMysqlService mysqlService;

    public MicroMysqlController(MicroMysqlService mysqlService) {
        this.mysqlService = mysqlService;
    }

    @PostMapping("/init")
    public void init(int tables, int tableSize) {
        mysqlService.init(tables, tableSize);
    }

    @PostMapping("/branch")
    public boolean branch(@RequestBody MicroRootService.BranchRequest request) {
        return invoke(() -> mysqlService.doBranch(request.tableId(), request.readSet(), request.writeSet()));
    }

    @PostMapping("/branch-txn")
    public boolean branchTxn(@RequestBody MicroRootService.BranchRequest request) {
        return invoke(() -> mysqlService.doBranchTxn(request.tableId(), request.readSet(), request.writeSet()));
    }

}
