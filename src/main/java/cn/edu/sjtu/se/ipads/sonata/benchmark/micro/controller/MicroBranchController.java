package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroPgService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/micro")
public class MicroBranchController {
    private final MicroMysqlService mysqlService;
    private final MicroPgService pgService;

    public MicroBranchController(MicroMysqlService mysqlService,
                                 MicroPgService pgService) {
        // Used when being requested as db service provider
        this.mysqlService = mysqlService;
        this.pgService = pgService;
    }

    @PostMapping("/branch/mysql")
    public boolean mysqlBranch(@RequestBody MicroRootService.BranchRequest request) {
        try {
            mysqlService.doBranch(request.tableId(), request.readSet(), request.writeSet());
        } catch (PessimisticLockingFailureException e) {
            // Likely intra-branch deadlock
            return false;
        } catch (CannotCreateTransactionException e) {
            // Likely timeout caused by inter-branch deadlock
            return false;
        }
        return true;
    }

    @PostMapping("/branch/pg")
    public boolean pgBranch(@RequestBody MicroRootService.BranchRequest request) {
        try {
            pgService.doBranch(request.tableId(), request.readSet(), request.writeSet());
        } catch (PessimisticLockingFailureException e) {
            // Likely intra-branch deadlock
            return false;
        } catch (CannotCreateTransactionException e) {
            // Likely timeout caused by inter-branch deadlock
            return false;
        } catch (TransactionSystemException e) {
            // Likely caused by commit (which is branch prepare indeed) failure
            return false;
        }
        return true;
    }

    @PostMapping("/init/mysql")
    public void mysqlInit(int tables, int tableSize) {
        mysqlService.init(tables, tableSize);
    }

    @PostMapping("/init/pg")
    public void pgInit(int tables, int tableSize) {
        pgService.init(tables, tableSize);
    }
}
