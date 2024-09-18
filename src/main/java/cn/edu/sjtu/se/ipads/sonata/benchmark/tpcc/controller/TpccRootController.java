package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccRootService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc")
public class TpccRootController {
    public record WorkRequest(Setup setup, Transaction.TxnType type) {
    }

    private final TpccRootService tpccRootService;


    public TpccRootController(TpccRootService tpccRootService) {
        this.tpccRootService = tpccRootService;
    }

    @PostMapping("/init")
    public void init(int warehouses, boolean clearHistories) {
        tpccRootService.init(warehouses, clearHistories);
        tpccRootService.prepareDummyTable();
    }

    @PostMapping("/drop-tables")
    public void dropTables(int warehouses) {
        tpccRootService.dropTables(warehouses);
    }

    @PostMapping("/unit-of-work")
    public boolean workUnit(@RequestBody WorkRequest request) {
        return tpccRootService.doWork(request.setup, request.type, false, false);
    }

    @PostMapping("/unit-of-work-local-txn")
    public boolean workUnitLocalTxn(@RequestBody WorkRequest request) throws Throwable {
        return tpccRootService.doWork(request.setup, request.type, true, false);
    }

    @PostMapping("/unit-of-work-global-txn")
    public boolean workUnitGlobalTxn(@RequestBody WorkRequest request) throws Throwable {
        return workUnitGlobalTxnImpl(request, false);
    }

    @PostMapping("/unit-of-work-ticket")
    public boolean workUnitTicket(@RequestBody WorkRequest request) throws Throwable {
        return workUnitGlobalTxnImpl(request, true);
    }

    private boolean workUnitGlobalTxnImpl(WorkRequest request, boolean callTicket) throws Throwable {
        try {
            tpccRootService.doWorkGlobalTxn(request.setup, request.type, callTicket);
            return true;
        } catch (GlobalTransactionRollbackException e) {
            return false;
        }
    }
}
