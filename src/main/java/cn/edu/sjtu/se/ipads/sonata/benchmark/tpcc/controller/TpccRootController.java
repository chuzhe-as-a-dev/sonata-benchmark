package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccRootService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Transaction;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import io.seata.core.exception.TmTransactionException;
import org.springframework.web.bind.annotation.*;

import java.lang.reflect.UndeclaredThrowableException;

@RestController
@RequestMapping("/tpcc")
public class TpccRootController {
    public record WorkRequest(Distribution distribution, Transaction.TxnType type) {
    }

    private final TpccRootService workService;


    public TpccRootController(TpccRootService workService) {
        this.workService = workService;
    }

    @PostMapping("/init")
    public void init(int warehouses, boolean clearHistories) {
        workService.init(warehouses, clearHistories);
        workService.prepareDummyTable();
    }

    @PostMapping("/unit-of-work-txn")
    public boolean workUnitTxn(@RequestBody WorkRequest request) throws Throwable {
        try {
            workService.doWorkTxn(request.distribution, request.type);
        } catch (GlobalTransactionAbort e) {
            return false;
        } catch (UndeclaredThrowableException e) {
            Throwable cause = e.getCause();
            if (cause instanceof TmTransactionException & cause.getMessage().contains("transaction timeout")) {
                // Likely timeout caused by inter-branch deadlock
                return false;
            }
            throw cause;
        }
        return true;
    }

    @PostMapping("/unit-of-work-ticket")
    public boolean workUnitTicket(@RequestBody WorkRequest request) throws Throwable {
        try {
            workService.doWorkTicket(request.distribution, request.type);
        } catch (GlobalTransactionAbort e) {
            return false;
        } catch (UndeclaredThrowableException e) {
            Throwable cause = e.getCause();
            if (cause instanceof TmTransactionException & cause.getMessage().contains("transaction timeout")) {
                // Likely timeout caused by inter-branch deadlock
                return false;
            }
            throw cause;
        }
        return true;
    }

    @PostMapping("/unit-of-work")
    public boolean workUnit(@RequestBody WorkRequest request) {
        return workService.doWork(request.distribution, request.type, false);
    }
}
