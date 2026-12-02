package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar;

import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.ScalarTxnTemplate;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbCommitFailureException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.MicroWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar.loader.MicroScalarPgDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar.loader.MicroScalarPgRestorer;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;
import com.scalar.db.service.TransactionFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
public class MicroScalarPgService extends MicroScalarBaseService {

    private final ScalarTxnTemplate.Pg scalarTxnTemplate;
    private final MicroScalarPgDumper dumper;
    private final MicroScalarPgRestorer restorer;


    public MicroScalarPgService(@Qualifier("pgScalarFactory") TransactionFactory factory,
            @Qualifier("pgScalar2pcManager") TwoPhaseCommitTransactionManager manager,
            ScalarTxnTemplate.Pg scalarTxnTemplate, MicroScalarPgDumper dumper, MicroScalarPgRestorer restorer) {
        super(factory, manager);
        this.scalarTxnTemplate = scalarTxnTemplate;
        this.dumper = dumper;
        this.restorer = restorer;
    }

    public void restore(int tables, int tableSize) throws IOException, InterruptedException {
        restorer.restore(tables, tableSize);
    }

    public void dump(int tables, int tableSize) throws IOException, InterruptedException {
        dumper.dump(tables, tableSize);
    }

    public void restoreOrResetAndDump(int tables, int tableSize) throws Exception {
        if (dumper.isRestorable(tables, tableSize)) {
            restore(tables, tableSize);
        } else {
            init(tables, tableSize, true);
            dump(tables, tableSize);
        }
    }

    public void doWork(MicroWorkRequest request) throws TransactionException, ScalarDbCommitFailureException {
        super.doWork(request, scalarTxnTemplate);
    }

}
