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

    @PostMapping("/unit-of-work-txn")
    public boolean workUnitTxn(@RequestBody WorkRequest request) throws Throwable {
        return workUnitTxnImpl(request, false);
    }

    @PostMapping("/unit-of-work-ticket")
    public boolean workUnitTicket(@RequestBody WorkRequest request) throws Throwable {
        return workUnitTxnImpl(request, true);
    }

    private boolean workUnitTxnImpl(WorkRequest request, boolean callTicket) throws Throwable {
        try {
            tpccRootService.doWorkTxn(request.setup, request.type, callTicket);
            return true;
        } catch (GlobalTransactionRollbackException e) {
            return false;
        }

//        // seems unnecessary since we have smaller branch timeout now
//        catch (UndeclaredThrowableException e) {
//            Throwable cause = e.getCause();
//            if (cause instanceof TmTransactionException & cause.getMessage().contains("transaction timeout")) {
//                // Likely timeout caused by inter-branch deadlock
//                return false;
//            }
//            throw cause;
//        }
    }

    @PostMapping("/unit-of-work")
    public boolean workUnit(@RequestBody WorkRequest request) {
        return tpccRootService.doWork(request.setup, request.type, false);
    }
}
