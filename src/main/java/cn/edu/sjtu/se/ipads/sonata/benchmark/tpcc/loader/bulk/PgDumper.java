package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

import cn.edu.sjtu.se.ipads.sonata.benchmark.CommandRunner;
import cn.edu.sjtu.se.ipads.sonata.benchmark.DatabaseEndpoint;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.PgEpoxyTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.PgTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
public abstract class PgDumper implements Dumper {

    private final String DbName = "sonata";
    private final Tables tables;

    private DataSourceProperties dataSourceProperties;

    public PgDumper(Tables tables) {
        this.tables = tables;
    }

    @Autowired
    public void setDataSourceProperties(@Qualifier("pgProperties") DataSourceProperties dataSourceProperties) {
        this.dataSourceProperties = dataSourceProperties;
    }

    @Override
    public void dump(int warehouses) throws IOException, InterruptedException {
        // Construct the pg_dump command
        List<String> command = new ArrayList<>();
        command.add("pg_dump");
        command.add("--user=" + dataSourceProperties.getUsername());
        command.add("--dbname=" + DbName);
        DatabaseEndpoint endpoint = DatabaseEndpoint.from(dataSourceProperties, 5432);
        command.add("--host=" + endpoint.host());
        command.add("--port=" + endpoint.port());
        command.add("--file=" + dumpFile(warehouses));

        for (int wId = 1; wId <= warehouses; wId++) {
            command.add("--table=" + tables.item(wId));
            command.add("--table=" + tables.warehouse(wId));
            command.add("--table=" + tables.stock(wId));
            command.add("--table=" + tables.district(wId));
            command.add("--table=" + tables.customer(wId));
            command.add("--table=" + tables.history(wId));
            command.add("--table=" + tables.order(wId));
            command.add("--table=" + tables.newOrder(wId));
            command.add("--table=" + tables.orderLine(wId));
        }

        Map<String, String> env = Map.of("PGPASSWORD", dataSourceProperties.getPassword());
        CommandRunner.run("PostgreSQL dump", command, null, null, env);
    }

    @Component
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
    public static class Ordinary extends PgDumper {

        public Ordinary(PgTables tables) {
            super(tables);
        }

        public static String dumpFileImpl(int warehouses) {
            return "dumps/tpcc_pg_%d.sql".formatted(warehouses);
        }

        public String dumpFile(int warehouses) {
            return dumpFileImpl(warehouses);
        }

    }

    @Component
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
    public static class Epoxy extends PgDumper {

        public Epoxy(PgEpoxyTables tables) {
            super(tables);
        }

        public static String dumpFileImpl(int warehouses) {
            return "dumps/tpcc_pg_epoxy_%d.sql".formatted(warehouses);
        }

        public String dumpFile(int warehouses) {
            return dumpFileImpl(warehouses);
        }

    }

}
