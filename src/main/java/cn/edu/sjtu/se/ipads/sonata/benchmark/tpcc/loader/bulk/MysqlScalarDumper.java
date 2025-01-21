package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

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
@Component
public class MysqlScalarDumper implements Dumper {

    private final String DbName = "tpcc_scalar";
    private DataSourceProperties dataSourceProperties;

    public static String dumpFileImpl(int warehouses) {
        return "dumps/tpcc_mysql_scalar_%d.sql".formatted(warehouses);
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
        command.add("--databases");
        command.add(DbName);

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

    public String dumpFile(int warehouses) {
        return dumpFileImpl(warehouses);
    }

}
