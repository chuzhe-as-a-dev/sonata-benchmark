package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.BranchRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroPgService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.base.Outcomes.conclude;


@Slf4j
@RestController
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
@RequestMapping("/micro")
public class MicroPgController {
    private final MicroPgService service;

    public MicroPgController(MicroPgService service) {
        this.service = service;
    }

    @PostMapping("/jdbc/pg/control/init")
    public void init(int tables, int tableSize, boolean drop) {
        service.init(tables, tableSize, drop);
    }

    @PostMapping("/no-txn/pg/branches")
    public boolean branch(@RequestBody BranchRequest request) {
        try {
            service.doBranch(request.tableId(), request.readSet(), request.writeSet());
            return true;
        } catch (Exception e) {
            log.warn(e.getMessage(), e);
            return false;
        }
    }

    @PostMapping({"/local-txn/pg/branches", "/global-txn/pg/branches"})
    public boolean branchTxn(@RequestBody BranchRequest request) {
        return conclude(() -> service.doBranchTxn(request.tableId(), request.readSet(), request.writeSet(), null))
                == AttemptOutcome.SUCCESS;
    }

    @PostMapping("/ticket/pg/branches")
    public boolean branchTicket(@RequestBody WithTicket<BranchRequest> request) {
        return conclude(() -> service.doBranchTxn(request.wrapped().tableId(), request.wrapped().readSet(),
                request.wrapped().writeSet(), request.ticket())) == AttemptOutcome.SUCCESS;
    }

}
