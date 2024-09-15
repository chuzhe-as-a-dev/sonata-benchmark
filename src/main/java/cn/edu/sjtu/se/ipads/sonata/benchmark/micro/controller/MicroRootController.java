package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
import cn.edu.sjtu.se.ipads.sonata.exception.BranchFailureException;
import io.seata.core.exception.TmTransactionException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.UndeclaredThrowableException;


@RestController
@RequestMapping("/micro")
public class MicroRootController {

    private final MicroRootService workService;

    public MicroRootController(MicroRootService workService) {
        this.workService = workService;
    }

    @PostMapping("/init")
    public void init(int tables, int tableSize) {
        workService.init(tables, tableSize);
        workService.prepareDummyTable();
    }

    @PostMapping("/unit-of-work-txn")
    public boolean workUnitTxn(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
                               int tableSize) throws Throwable {
        try {
            workService.doWorkTxn(pgPercentage, branches, readsPerBranch, writesPerBranch, tableSize);
        } catch (BranchFailureException e) {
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
    public boolean workUnit(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, int tableSize) {
        try {
            workService.doWork(pgPercentage, branches, readsPerBranch, writesPerBranch, tableSize);
            return true;
        } catch (BranchFailureException e) {
            return false;
        }
    }
}
