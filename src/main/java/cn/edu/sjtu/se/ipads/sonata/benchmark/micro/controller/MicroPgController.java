package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.MindfulController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroPgService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/micro/pg")
public class MicroPgController extends MindfulController {
    private final MicroPgService pgService;

    public MicroPgController(MicroPgService pgService) {
        this.pgService = pgService;
    }

    @PostMapping("/init")
    public void init(int tables, int tableSize) {
        pgService.init(tables, tableSize);
    }

    @PostMapping("/branch")
    public boolean branch(@RequestBody MicroRootService.BranchRequest request) {
        return invoke(() -> pgService.doBranch(request.tableId(), request.readSet(), request.writeSet()));
    }

    @PostMapping("/branch-txn")
    public boolean branchTxn(@RequestBody MicroRootService.BranchRequest request) {
        return invoke(() -> pgService.doBranchTxn(request.tableId(), request.readSet(), request.writeSet()));
    }

}
