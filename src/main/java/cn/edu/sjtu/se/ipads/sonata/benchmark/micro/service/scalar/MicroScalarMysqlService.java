package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar;

import cn.edu.sjtu.se.ipads.sonata.Routines;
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


    public MicroScalarMysqlService(@Qualifier("mysqlScalarFactory") TransactionFactory factory,
            @Qualifier("mysqlScalar2pcManager") TwoPhaseCommitTransactionManager manager,
            @Qualifier("mysqlDataSource") DataSource dataSource) {
        super(factory, manager);

        this.jdbcClient = JdbcClient.create(dataSource);
    }

    public void init(int tables, int tableSize,
            boolean drop) throws IOException, SchemaLoaderException, TransactionException, ExecutionException {
        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);

        super.init(tables, tableSize, drop);
    }

    public void doBranch(int tableId, List<Integer> readSet, List<Integer> writeSet,
            String txnId) throws TransactionException {

    }
}
