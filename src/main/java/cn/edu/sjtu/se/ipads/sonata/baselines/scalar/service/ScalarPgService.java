package cn.edu.sjtu.se.ipads.sonata.baselines.scalar.service;

import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
public class ScalarPgService extends ScalarBaseService {

    ScalarPgService(@Qualifier("pgScalar2pcManager") TwoPhaseCommitTransactionManager manager) throws IOException {
        super(manager);
    }

}
