package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.ScalarTxnTemplate;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbCommitFailureException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.MicroWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar.loader.MicroScalarMysqlDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar.loader.MicroScalarMysqlRestorer;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.storage.ExecutionException;
import com.scalar.db.exception.transaction.TransactionException;
import com.scalar.db.schemaloader.SchemaLoaderException;
import com.scalar.db.service.TransactionFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.IOException;

@Service
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
public class MicroScalarMysqlService extends MicroScalarBaseService {

    private final ScalarTxnTemplate.Mysql scalarTxnTemplate;
    private final MicroScalarMysqlDumper dumper;
    private final MicroScalarMysqlRestorer restorer;
    private final JdbcClient jdbcClient;  // for bookkeeping only

    public MicroScalarMysqlService(@Qualifier("mysqlScalarFactory") TransactionFactory factory,
            @Qualifier("mysqlScalar2pcManager") TwoPhaseCommitTransactionManager manager,
            ScalarTxnTemplate.Mysql scalarTxnTemplate, MicroScalarMysqlDumper dumper,
            MicroScalarMysqlRestorer restorer, @Qualifier("mysqlDataSource") DataSource dataSource) {
        super(factory, manager);
        this.scalarTxnTemplate = scalarTxnTemplate;
        this.dumper = dumper;
        this.restorer = restorer;
        this.jdbcClient = JdbcClient.create(dataSource);
    }

    public void init(int tables, int tableSize,
            boolean drop) throws IOException, SchemaLoaderException, TransactionException, ExecutionException {
        Routines.cleanMysqlBinLogs(jdbcClient);

        super.init(tables, tableSize, drop);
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
