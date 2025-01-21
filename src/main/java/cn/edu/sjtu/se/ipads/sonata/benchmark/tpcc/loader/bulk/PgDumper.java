package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.PgEpoxyTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.PgTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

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
        command.add("--host=localhost");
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

        // Create a process builder to execute the command
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.environment().put("PGPASSWORD", dataSourceProperties.getPassword());

        // Start the process
        Process process = pb.start();

        // Wait for the process to complete
        int exitCode = process.waitFor();
        if (exitCode == 0) {
            log.info("PostgreSQL dump completed successfully.");
        } else {
            log.error("PostgreSQL dump failed with exit code: {}", exitCode);

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getErrorStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    // Print each line of the error output
                    log.error("stderr: {}", line);
                }
            }

            throw new IOException("PostgreSQL restore failed");
        }
    }

    @Component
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
