package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccRootService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@RequestMapping("/tpcc")
public class TpccRootController {
    private final TpccRootService tpccRootService;

    public TpccRootController(TpccRootService tpccRootService) {
        this.tpccRootService = tpccRootService;
    }

    @PostMapping("/init")
    public void init(int warehouses, boolean clearHistories, Optional<Integer> restoreDumpWarehouseNum) {
        if (restoreDumpWarehouseNum.isPresent()) {
            tpccRootService.restore(restoreDumpWarehouseNum.get());
        } else {
            tpccRootService.init(warehouses, clearHistories);
        }
        tpccRootService.prepareDummyTable();
    }

    @PostMapping("/restore")
    public void restore(int warehouses) {
        tpccRootService.restore(warehouses);
    }

    @PostMapping("/dump")
    public void dump(int warehouses) {
        tpccRootService.dump(warehouses);
    }

    @PostMapping("/drop-tables")
    public void dropTables(int warehouses) {
        tpccRootService.dropTables(warehouses);
    }

    @PostMapping("/reset-and-dump")
    public void resetAndDump(int warehouses) {
        tpccRootService.resetAndDump(warehouses);
    }

    @PostMapping("/unit-of-work")
    public boolean workUnit(@RequestBody WorkRequest request) {
        return tpccRootService.doWork(request.setup, request.type, false, false);
    }

    @PostMapping("/unit-of-work-local-txn")
    public boolean workUnitLocalTxn(@RequestBody WorkRequest request) {
        return tpccRootService.doWork(request.setup, request.type, true, false);
    }

    @PostMapping("/unit-of-work-global-txn")
    public boolean workUnitGlobalTxn(@RequestBody WorkRequest request) {
        return workUnitGlobalTxnImpl(request, false);
    }

    @PostMapping("/unit-of-work-ticket")
    public boolean workUnitTicket(@RequestBody WorkRequest request) {
        return workUnitGlobalTxnImpl(request, true);
    }

    private boolean workUnitGlobalTxnImpl(WorkRequest request, boolean callTicket) {
        try {
            tpccRootService.doWorkGlobalTxn(request.setup, request.type, callTicket);
            return true;
        } catch (GlobalTransactionRollbackException e) {
            return false;
        }
    }

    public record WorkRequest(Setup setup, Transaction.TxnType type) {
    }
}
