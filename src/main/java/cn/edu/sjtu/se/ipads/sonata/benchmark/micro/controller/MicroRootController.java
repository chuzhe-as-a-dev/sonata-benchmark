package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
import cn.edu.sjtu.se.ipads.sonata.exception.BranchFailureException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/micro")
@Slf4j
public class MicroRootController {

    private final MicroRootService workService;

    public MicroRootController(MicroRootService workService) {
        this.workService = workService;
    }

    @PostMapping("/init")
    public void init(int tables, int tableSize, boolean drop, Mode mode) throws Exception {
        workService.init(tables, tableSize, drop, mode);
    }

    @PostMapping("/restore")
    public void restore(int tables, int tableSize, Mode mode) throws Exception {
        workService.restore(tables, tableSize, mode);
    }

    @PostMapping("/dump")
    public void dump(int tables, int tableSize, Mode mode) throws Exception {
        workService.dump(tables, tableSize, mode);
    }

    @PostMapping("/unit-of-work")
    public boolean workUnit(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, double skewness,
            int tableSize) {
        try {
            workService.doWork(pgPercentage, branches, readsPerBranch, writesPerBranch, skewness, tableSize,
                    Mode.NO_TXN);
            return true;
        } catch (BranchFailureException e) {
            return false;
        }
    }

    @PostMapping("/unit-of-work-local-txn")
    public boolean workUnitLocalTxn(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
            double skewness, int tableSize) {
        try {
            workService.doWork(pgPercentage, branches, readsPerBranch, writesPerBranch, skewness, tableSize,
                    Mode.LOCAL_TXN);
            return true;
        } catch (BranchFailureException e) {
            return false;
        }
    }

    @PostMapping("/unit-of-work-global-txn")
    public boolean workUnitGlobalTxn(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
            double skewness, int tableSize) {
        try {
            workService.doWorkGlobalTxn(pgPercentage, branches, readsPerBranch, writesPerBranch, skewness, tableSize,
                    Mode.GLOBAL_TXN);
            return true;
        } catch (BranchFailureException e) {
            return false;
        } catch (RuntimeException e) {
            if (e.getCause() instanceof BranchFailureException) {
                return false;
            }
            throw e;
        }
    }

    @PostMapping("/unit-of-work-ticket")
    public boolean workUnitTicket(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
            double skewness, int tableSize) {
        try {
            workService.doWorkGlobalTxn(pgPercentage, branches, readsPerBranch, writesPerBranch, skewness, tableSize,
                    Mode.TICKET);
            return true;
        } catch (BranchFailureException e) {
            return false;
        }
    }

}
