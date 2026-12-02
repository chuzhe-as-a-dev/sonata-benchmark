package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Dumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.MysqlRestorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.MysqlScalarDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgRestorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgScalarDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Restorer;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import com.scalar.db.schemaloader.SchemaLoaderException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.IOException;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE;
import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

// Manages a TPC-C dataset under ScalarDB on one database: loads, dumps, restores and clears it
public class TpccScalarDatasetManagement {
    private final ScalarLoader loader;
    private final Dumper dumper;
    private final Restorer restorer;

    protected TpccScalarDatasetManagement(ScalarLoader loader, Dumper dumper, Restorer restorer) {
        this.loader = loader;
        this.dumper = dumper;
        this.restorer = restorer;
    }

    public void init(int warehouses, boolean skipItemLoad, int concurrency) throws SchemaLoaderException {
        loader.init(warehouses, skipItemLoad, concurrency);
        afterChange();
    }

    // Replaces the tables' contents with the dump's
    public void restore(int warehouses) throws IOException, InterruptedException, SchemaLoaderException {
        loader.clearTables();
        restorer.restore(warehouses);
        afterChange();
    }

    public void dump(int warehouses) throws IOException, InterruptedException {
        dumper.dump(warehouses);
    }

    public void clearTables() throws SchemaLoaderException {
        loader.clearTables();
        afterChange();
    }

    public void resetAndDump(int warehouses, boolean skipItemLoad, int concurrency) throws Exception {
        loader.clearTables();
        loader.init(warehouses, skipItemLoad, concurrency);
        dumper.dump(warehouses);
        afterChange();
    }

    public void restoreOrResetAndDump(int warehouses, boolean skipItemLoad, int concurrency) throws Exception {
        if (dumper.isRestorable(warehouses)) {
            restore(warehouses);
        } else {
            resetAndDump(warehouses, skipItemLoad, concurrency);
        }
    }

    // After the tables changed
    protected void afterChange() {
    }

    @Component
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    public static class Mysql extends TpccScalarDatasetManagement {
        private final JdbcClient jdbcClient;

        public Mysql(ScalarLoader.Mysql loader, MysqlScalarDumper dumper, MysqlRestorer.Scalar restorer,
                @Qualifier("mysqlDataSource") DataSource dataSource) {
            super(loader, dumper, restorer);
            this.jdbcClient = JdbcClient.create(dataSource);
        }

        // MySQL's binary logs are purged as soon as possible after every change
        @Override
        protected void afterChange() {
            Routines.cleanMysqlBinLogs(jdbcClient);
        }
    }

    @Component
    @ConditionalOnSonataRole(PG_SERVICE)
    public static class Pg extends TpccScalarDatasetManagement {
        public Pg(ScalarLoader.Pg loader, PgScalarDumper dumper, PgRestorer.Scalar restorer) {
            super(loader, dumper, restorer);
        }
    }
}
