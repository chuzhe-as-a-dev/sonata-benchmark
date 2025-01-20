package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar;

import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.ScalarTxnTemplate;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithTxnId;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbCommitFailureException;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbUserAbortException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.BranchRequest;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;
import com.scalar.db.service.TransactionFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroRootService.makeWorkingSet;

@Service
public class MicroScalarPgService extends MicroScalarBaseService {

    private final ScalarTxnTemplate scalarTxnTemplate;


    public MicroScalarPgService(@Qualifier("pgScalarFactory") TransactionFactory factory,
            @Qualifier("pgScalar2pcManager") TwoPhaseCommitTransactionManager manager,
            ScalarTxnTemplate scalarTxnTemplate) {
        super(factory, manager);
        this.scalarTxnTemplate = scalarTxnTemplate;
    }

    public void doWork(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
            int tableSize) throws TransactionException, ScalarDbCommitFailureException {
        scalarTxnTemplate.execute(new ScalarTxnTemplate.Callback() {
            private final Set<Integer> usedKeys = new HashSet<>();
            private int currentBranch = 0;

            @Override
            public boolean hasNext() {
                return currentBranch < branches;
            }

            @Override
            public DbType doNext(String txnId) throws ScalarDbUserAbortException {
                var readSet = makeWorkingSet(readsPerBranch, tableSize, usedKeys);
                var writeSet = makeWorkingSet(writesPerBranch, tableSize, usedKeys);
                boolean callPg = ThreadLocalRandom.current().nextInt(100) < pgPercentage;
                String url = callPg ? "/micro/scalar/pg/branch" : "/micro/scalar/mysql/branch";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                Boolean ok = client.post()
                        .uri(url)
                        .body(new WithTxnId<>(new BranchRequest(currentBranch, readSet, writeSet), txnId))
                        .retrieve()
                        .body(Boolean.class);
                Objects.requireNonNull(ok,
                        "Micro benchmark %d-th scalar branch response body unavailable".formatted(currentBranch));

                if (!ok) {
                    throw new ScalarDbUserAbortException("Micro");
                }

                currentBranch++;
                return callPg ? DbType.PG : DbType.MySQL;
            }
        });
    }

}
