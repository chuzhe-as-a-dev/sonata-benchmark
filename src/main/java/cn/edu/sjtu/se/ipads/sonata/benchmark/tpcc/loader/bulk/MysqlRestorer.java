package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Dumper.DbName;

@Slf4j
public abstract class MysqlRestorer implements Restorer {

    private DataSourceProperties dataSourceProperties;

    @Autowired
    public void setDataSourceProperties(@Qualifier("mysqlProperties") DataSourceProperties dataSourceProperties) {
        this.dataSourceProperties = dataSourceProperties;
    }

    @Override
    public void restore(int warehouses) throws IOException, InterruptedException {

        List<String> command = new ArrayList<>();
        command.add("mysql");
        command.add("--user=" + dataSourceProperties.getUsername());
        command.add("--password=" + dataSourceProperties.getPassword());
        command.add(DbName);

        // Create a process builder to execute the command
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectInput(new File(dumpFile(warehouses)));

        // Start the process
        Process process = pb.start();

        // Wait for the process to complete
        int exitCode = process.waitFor();
        if (exitCode == 0) {
            log.info("MySQL restore completed successfully.");
        } else {
            log.error("MySQL restore failed with exit code: {}", exitCode);
            log.error("stderr: {}", process.getErrorStream().toString());
        }
    }

    @Component
    public static class Ordinary extends MysqlRestorer {

        public String dumpFile(int warehouses) {
            return MysqlDumper.Ordinary.dumpFileImpl(warehouses);
        }

    }

    @Component
    public static class Epoxy extends MysqlRestorer {

        public String dumpFile(int warehouses) {
            return MysqlDumper.Epoxy.dumpFileImpl(warehouses);
        }

    }

}
