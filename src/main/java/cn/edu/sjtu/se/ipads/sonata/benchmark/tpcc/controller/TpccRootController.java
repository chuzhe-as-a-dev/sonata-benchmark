package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccRootService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;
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
    public void init(int warehouses, boolean clearHistories, Optional<Boolean> skipItemLoad,
            Optional<Integer> concurrency, Mode mode) throws Exception {
        tpccRootService.init(warehouses, clearHistories, skipItemLoad, concurrency, mode);
    }

    @PostMapping("/restore")
    public void restore(int warehouses, Mode mode) throws Exception {
        tpccRootService.restore(warehouses, mode);
    }

    @PostMapping("/dump")
    public void dump(int warehouses, Mode mode) throws Exception {
        tpccRootService.dump(warehouses, mode);
    }

    @PostMapping("/drop-tables")
    public void dropTables(int warehouses, Mode mode) {
        tpccRootService.dropTables(warehouses, mode);
    }

    @PostMapping("/reset-and-dump")
    public void resetAndDump(int warehouses, Optional<Boolean> skipItemLoad, Optional<Integer> concurrency,
            Mode mode) throws Exception {
        tpccRootService.resetAndDump(warehouses, skipItemLoad, concurrency, mode);
    }

    @PostMapping("/unit-of-work")
    public boolean workUnit(@RequestBody WorkRequest request) {
        return tpccRootService.doWork(request.setup, request.type, Mode.NO_TXN);
    }

    @PostMapping("/unit-of-work-local-txn")
    public boolean workUnitLocalTxn(@RequestBody WorkRequest request) {
        return tpccRootService.doWork(request.setup, request.type, Mode.LOCAL_TXN);
    }

    @PostMapping("/unit-of-work-global-txn")
    public boolean workUnitGlobalTxn(@RequestBody WorkRequest request) {
        return tpccRootService.doWork(request.setup, request.type, Mode.GLOBAL_TXN);
    }

    @PostMapping("/unit-of-work-ticket")
    public boolean workUnitTicket(@RequestBody WorkRequest request) {
        return tpccRootService.doWork(request.setup, request.type, Mode.TICKET);
    }

    public record WorkRequest(Setup setup, Transaction.TxnType type) {
    }
}
