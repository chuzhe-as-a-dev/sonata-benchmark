package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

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

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Dumper.DbName;

@Slf4j
public abstract class PgRestorer implements Restorer {

    private DataSourceProperties dataSourceProperties;

    @Autowired
    public void setDataSourceProperties(@Qualifier("pgProperties") DataSourceProperties dataSourceProperties) {
        this.dataSourceProperties = dataSourceProperties;
    }

    @Override
    public void restore(int warehouses) throws IOException, InterruptedException {

        // pg_restore -U username -d database_name -F c tables_dump.dump

        List<String> command = new ArrayList<>();
        command.add("psql");
        command.add("--user=" + dataSourceProperties.getUsername());
        command.add("--dbname=" + DbName);
        command.add("--host=localhost");
        command.add("--file=" + dumpFile(warehouses));

        // Create a process builder to execute the command
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.environment().put("PGPASSWORD", dataSourceProperties.getPassword());

        // Start the process
        Process process = pb.start();

        // Wait for the process to complete
        int exitCode = process.waitFor();
        if (exitCode == 0) {
            log.info("PostgreSQL restore completed successfully.");
        } else {
            log.error("PostgreSQL restore failed with exit code: {}", exitCode);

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
    public static class Ordinary extends PgRestorer {

        public String dumpFile(int warehouses) {
            return PgDumper.Ordinary.dumpFileImpl(warehouses);
        }

    }

    @Component
    public static class Epoxy extends PgRestorer {

        public String dumpFile(int warehouses) {
            return PgDumper.Epoxy.dumpFileImpl(warehouses);
        }

    }

}
