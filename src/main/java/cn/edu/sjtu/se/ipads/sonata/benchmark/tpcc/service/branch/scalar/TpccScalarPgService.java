package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar;

import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.ScalarTxnTemplate;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;


@Service
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
public class TpccScalarPgService extends TpccScalarServiceBase {
    public TpccScalarPgService(
            @Qualifier("pgScalar2pcManager") TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager,
            @Qualifier("pgScalarManager") DistributedTransactionManager distributedTransactionManager,
            ScalarTxnTemplate.Pg scalarTxnTemplate) {
        super(twoPhaseCommitTransactionManager, distributedTransactionManager, scalarTxnTemplate);
    }
}
