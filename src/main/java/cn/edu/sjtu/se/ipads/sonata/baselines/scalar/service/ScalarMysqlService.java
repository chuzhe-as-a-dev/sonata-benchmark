package cn.edu.sjtu.se.ipads.sonata.baselines.scalar.service;

import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class ScalarMysqlService extends ScalarBaseService {

    public ScalarMysqlService(@Qualifier("mysqlScalar2pcManager") TwoPhaseCommitTransactionManager manager) {
        super(manager);
    }

}
