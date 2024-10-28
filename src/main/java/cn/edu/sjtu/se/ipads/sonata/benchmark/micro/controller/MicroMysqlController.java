package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.MindfulController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@Slf4j
@RestController
@RequestMapping("/micro/mysql")
public class MicroMysqlController extends MindfulController {
    private final MicroMysqlService service;

    public MicroMysqlController(MicroMysqlService service) {
        this.service = service;
    }

    @PostMapping("/init")
    public void init(int tables, int tableSize, boolean drop) {
        service.init(tables, tableSize, drop);
    }

    @PostMapping("/branch")
    public boolean branch(@RequestBody MicroRootService.BranchRequest request) {
        try {
            service.doBranch(request.tableId(), request.readSet(), request.writeSet());
            return true;
        } catch (Exception e) {
            log.warn(e.getMessage(), e);
            return false;
        }
    }

    @PostMapping("/branch-txn")
    public boolean branchTxn(@RequestBody MicroRootService.BranchRequest request) {
        return invoke(() -> service.doBranchTxn(request.tableId(), request.readSet(), request.writeSet(), null));
    }

    @PostMapping("/branch-ticket")
    public boolean branchTicket(@RequestBody WithTicket<MicroRootService.BranchRequest> request) {
        return invoke(() -> service.doBranchTxn(request.wrapped().tableId(), request.wrapped().readSet(),
                request.wrapped().writeSet(), request.ticket()));
    }

}
