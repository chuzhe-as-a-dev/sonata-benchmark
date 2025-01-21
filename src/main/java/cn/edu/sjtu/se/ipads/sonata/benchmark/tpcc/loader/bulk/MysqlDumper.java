package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.MysqlEpoxyTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.MysqlTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

@Slf4j
public abstract class MysqlDumper implements Dumper {

    private final String DbName = "sonata";
    private final Tables tables;

    private DataSourceProperties dataSourceProperties;

    public MysqlDumper(Tables tables) {
        this.tables = tables;
    }

    @Autowired
    public void setDataSourceProperties(@Qualifier("mysqlProperties") DataSourceProperties dataSourceProperties) {
        this.dataSourceProperties = dataSourceProperties;
    }

    public void dump(int warehouses) throws IOException, InterruptedException {
        // Construct the mysqldump command
        List<String> command = new ArrayList<>();
        command.add("mysqldump");
        command.add("--user=" + dataSourceProperties.getUsername());
        command.add("--password=" + dataSourceProperties.getPassword());
        command.add("--no-tablespaces");
        command.add(DbName);

        for (int wId = 1; wId <= warehouses; wId++) {
            command.add(tables.item(wId));
            command.add(tables.warehouse(wId));
            command.add(tables.stock(wId));
            command.add(tables.district(wId));
            command.add(tables.customer(wId));
            command.add(tables.history(wId));
            command.add(tables.order(wId));
            command.add(tables.newOrder(wId));
            command.add(tables.orderLine(wId));
        }

        // Create a process builder to execute the command
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectOutput(new File(dumpFile(warehouses)));

        // Start the process
        Process process = pb.start();

        // Wait for the process to complete
        int exitCode = process.waitFor();
        if (exitCode == 0) {
            log.info("MySQL dump completed successfully.");
        } else {
            log.error("MySQL dump failed with exit code: {}", exitCode);

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getErrorStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    // Print each line of the error output
                    log.error("stderr: {}", line);
                }
            }

            throw new IOException("MySQL dump failed");
        }

    }

    @Component
    public static class Ordinary extends MysqlDumper {

        public Ordinary(MysqlTables tables) {
            super(tables);
        }

        public static String dumpFileImpl(int warehouses) {
            return "dumps/tpcc_mysql_%d.sql".formatted(warehouses);
        }

        public String dumpFile(int warehouses) {
            return dumpFileImpl(warehouses);
        }

    }

    @Component
    public static class Epoxy extends MysqlDumper {

        public Epoxy(MysqlEpoxyTables tables) {
            super(tables);
        }

        public static String dumpFileImpl(int warehouses) {
            return "dumps/tpcc_mysql_epoxy_%d.sql".formatted(warehouses);
        }

        public String dumpFile(int warehouses) {
            return dumpFileImpl(warehouses);
        }

    }

}
