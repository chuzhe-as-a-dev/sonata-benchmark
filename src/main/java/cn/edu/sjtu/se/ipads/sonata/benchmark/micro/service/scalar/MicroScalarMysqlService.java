package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar;

import cn.edu.sjtu.se.ipads.sonata.Routines;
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
import java.util.List;

@Service
public class MicroScalarMysqlService extends MicroScalarBaseService {

    private final JdbcClient jdbcClient;  // for bookkeeping only
    private final MicroScalarMysqlDumper dumper;
    private final MicroScalarMysqlRestorer restorer;

    public MicroScalarMysqlService(@Qualifier("mysqlScalarFactory") TransactionFactory factory,
            @Qualifier("mysqlScalar2pcManager") TwoPhaseCommitTransactionManager manager,
            @Qualifier("mysqlDataSource") DataSource dataSource, MicroScalarMysqlDumper dumper,
            MicroScalarMysqlRestorer restorer) {
        super(factory, manager);

        this.jdbcClient = JdbcClient.create(dataSource);
        this.dumper = dumper;
        this.restorer = restorer;
    }

    public void init(int tables, int tableSize,
            boolean drop) throws IOException, SchemaLoaderException, TransactionException, ExecutionException {
        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);

        super.init(tables, tableSize, drop);
    }

    public void restore(int tables, int tableSize) throws IOException, InterruptedException {
        restorer.restore(tables, tableSize);
    }

    public void dump(int tables, int tableSize) throws IOException, InterruptedException {
        dumper.dump(tables, tableSize);
    }

    public void doBranch(int tableId, List<Integer> readSet, List<Integer> writeSet,
            String txnId) throws TransactionException {

    }
}
