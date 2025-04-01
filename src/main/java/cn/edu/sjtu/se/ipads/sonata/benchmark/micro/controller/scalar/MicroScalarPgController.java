package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller.scalar;

import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithTxnId;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbCommitFailureException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.BranchRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar.MicroScalarPgService;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import com.scalar.db.exception.storage.ExecutionException;
import com.scalar.db.exception.transaction.TransactionException;
import com.scalar.db.schemaloader.SchemaLoaderException;
import com.scalar.db.transaction.consensuscommit.UncommittedRecordException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@Slf4j
@RestController
@RequestMapping("/micro/scalar/pg")
public class MicroScalarPgController {

    private final MicroScalarPgService service;

    public MicroScalarPgController(MicroScalarPgService service) {
        this.service = service;
    }

    @PostMapping("/init")
    public void init(int tables, int tableSize,
            boolean drop) throws TransactionException, IOException, SchemaLoaderException, ExecutionException {
        service.init(tables, tableSize, drop);
    }

    @PostMapping("/restore")
    public void restore(int tables, int tableSize) throws IOException, InterruptedException {
        service.restore(tables, tableSize);
    }

    @PostMapping("/dump")
    public void dump(int tables, int tableSize) throws IOException, InterruptedException {
        service.dump(tables, tableSize);
    }

    @PostMapping("/unit-of-work")
    public boolean workUnit(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, double skewness,
            int tableSize) throws TransactionException, ScalarDbCommitFailureException {
        try {
            service.doWork(pgPercentage, branches, readsPerBranch, writesPerBranch, skewness, tableSize);
            return true;
        } catch (GlobalTransactionRollbackException e) {
            return false;
        }
    }

    @PostMapping("/branch")
    public boolean branch(@RequestBody WithTxnId<BranchRequest> requestWithTxnId) {
        try {
            service.doBranch(requestWithTxnId.wrapped().tableId(), requestWithTxnId.wrapped().readSet(),
                    requestWithTxnId.wrapped().writeSet(), requestWithTxnId.txnId());
            return true;
        } catch (UncommittedRecordException e) {
            // These are known exceptions that indicate expected serialization errors
            return false;
        } catch (Exception e) {
            log.warn(e.getMessage(), e);
            return false;
        }
    }

}
