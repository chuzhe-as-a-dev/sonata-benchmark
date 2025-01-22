package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.MysqlScalarDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.MysqlScalarRestorer;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.schemaloader.SchemaLoaderException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Properties;

@Service
public class TpccScalarMysqlService extends TpccScalarBranchService {

    private final JdbcClient jdbcClient;

    public TpccScalarMysqlService(@Qualifier("mysqlDataSource") DataSource dataSource,
            @Qualifier("mysqlScalarManager") DistributedTransactionManager manager,
            @Qualifier("mysqlScalarProps") Properties dbProps, Path tpccSchemaPath,
            @Qualifier("mysqlScalarManager") DistributedTransactionManager distributedTransactionManager,
            @Qualifier("mysqlScalar2pcManager") TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager,
            MysqlScalarDumper dumper, MysqlScalarRestorer restorer) {
        super(dumper, restorer, manager, dbProps, tpccSchemaPath, distributedTransactionManager,
                twoPhaseCommitTransactionManager);
        jdbcClient = JdbcClient.create(dataSource);
    }

    @Override
    public void init(int whCount, boolean skipItemLoad, int concurrency) throws SchemaLoaderException {
        super.init(whCount, skipItemLoad, concurrency);

        // Unlike PG, MySQL does not have helpers, and it needs to purge binary logs as soon as possible, so we call it
        // for every init
        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);
    }

    @Override
    public void restore(int whCount) throws IOException, InterruptedException {
        super.restore(whCount);

        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);
    }

    @Override
    public void resetAndDump(int warehouses, boolean skipItemLoad, int concurrency) throws Exception {
        super.resetAndDump(warehouses, skipItemLoad, concurrency);

        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);
    }

    @Override
    public void clearTables() throws SchemaLoaderException {
        super.clearTables();

        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);
    }

}
