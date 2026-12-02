package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.BranchRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroMysqlService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.base.Outcomes.conclude;


@Slf4j
@RestController
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
@RequestMapping("/micro")
public class MicroMysqlController {
    private final MicroMysqlService service;

    public MicroMysqlController(MicroMysqlService service) {
        this.service = service;
    }

    @PostMapping("/jdbc/mysql/control/init")
    public void init(int tables, int tableSize, boolean drop) {
        service.init(tables, tableSize, drop);
    }

    @PostMapping("/no-txn/mysql/branches")
    public boolean branch(@RequestBody BranchRequest request) {
        try {
            service.doBranch(request.tableId(), request.readSet(), request.writeSet());
            return true;
        } catch (Exception e) {
            log.warn(e.getMessage(), e);
            return false;
        }
    }

    @PostMapping({"/local-txn/mysql/branches", "/global-txn/mysql/branches"})
    public boolean branchTxn(@RequestBody BranchRequest request) {
        return conclude(() -> service.doBranchTxn(request.tableId(), request.readSet(), request.writeSet(), null))
                == AttemptOutcome.SUCCESS;
    }

    @PostMapping("/ticket/mysql/branches")
    public boolean branchTicket(@RequestBody WithTicket<BranchRequest> request) {
        return conclude(() -> service.doBranchTxn(request.wrapped().tableId(), request.wrapped().readSet(),
                request.wrapped().writeSet(), request.ticket())) == AttemptOutcome.SUCCESS;
    }

}
