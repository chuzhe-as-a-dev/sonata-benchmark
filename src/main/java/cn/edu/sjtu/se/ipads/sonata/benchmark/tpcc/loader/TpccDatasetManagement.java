package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Dumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.MysqlDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.MysqlRestorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgRestorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Restorer;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.IOException;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE;
import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

// Manages a TPC-C dataset of one database and table layout: loads, dumps, restores and drops it
public class TpccDatasetManagement {
    private final Loader loader;
    private final Dumper dumper;
    private final Restorer restorer;

    protected TpccDatasetManagement(Loader loader, Dumper dumper, Restorer restorer) {
        this.loader = loader;
        this.dumper = dumper;
        this.restorer = restorer;
    }

    public void init(int warehouses, boolean clearHistories) throws Exception {
        loader.init(warehouses, clearHistories);
        afterChange();
    }

    // Replaces the tables with the dump's
    public void restore(int warehouses) throws IOException, InterruptedException {
        loader.createSchema();
        loader.dropTables(warehouses);
        restorer.restore(warehouses);
        afterChange();
    }

    public void dump(int warehouses) throws IOException, InterruptedException {
        dumper.dump(warehouses);
    }

    public void dropTables(int warehouses) {
        loader.dropTables(warehouses);
    }

    public void resetAndDump(int warehouses) throws Exception {
        loader.dropTables(warehouses);
        loader.init(warehouses, false);
        dumper.dump(warehouses);
        afterChange();
    }

    public void restoreOrResetAndDump(int warehouses) throws Exception {
        if (dumper.isRestorable(warehouses)) {
            restore(warehouses);
        } else {
            resetAndDump(warehouses);
        }
    }

    // After the tables changed
    protected void afterChange() {
    }

    // MySQL's binary logs are purged as soon as possible after every change
    private abstract static class OnMysql extends TpccDatasetManagement {
        private final JdbcClient jdbcClient;

        OnMysql(Loader loader, Dumper dumper, Restorer restorer, DataSource dataSource) {
            super(loader, dumper, restorer);
            this.jdbcClient = JdbcClient.create(dataSource);
        }

        @Override
        protected void afterChange() {
            Routines.cleanMysqlBinLogs(jdbcClient);
        }
    }

    @Component
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    public static class MysqlOrdinary extends OnMysql {
        public MysqlOrdinary(Loader.MysqlOrdinary loader, MysqlDumper.Ordinary dumper, MysqlRestorer.Ordinary restorer,
                @Qualifier("mysqlDataSource") DataSource dataSource) {
            super(loader, dumper, restorer, dataSource);
        }
    }

    @Component
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    public static class MysqlEpoxy extends OnMysql {
        public MysqlEpoxy(Loader.MysqlEpoxy loader, MysqlDumper.Epoxy dumper, MysqlRestorer.Epoxy restorer,
                @Qualifier("mysqlDataSource") DataSource dataSource) {
            super(loader, dumper, restorer, dataSource);
        }
    }

    @Component
    @ConditionalOnSonataRole(PG_SERVICE)
    public static class PgOrdinary extends TpccDatasetManagement {
        public PgOrdinary(Loader.PgOrdinary loader, PgDumper.Ordinary dumper, PgRestorer.Ordinary restorer) {
            super(loader, dumper, restorer);
        }
    }

    @Component
    @ConditionalOnSonataRole(PG_SERVICE)
    public static class PgEpoxy extends TpccDatasetManagement {
        public PgEpoxy(Loader.PgEpoxy loader, PgDumper.Epoxy dumper, PgRestorer.Epoxy restorer) {
            super(loader, dumper, restorer);
        }
    }
}
