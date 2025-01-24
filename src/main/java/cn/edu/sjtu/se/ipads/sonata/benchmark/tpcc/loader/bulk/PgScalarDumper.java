package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

import cn.edu.sjtu.se.ipads.sonata.benchmark.CommandRunner;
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
@Component
public class PgScalarDumper implements Dumper {

    private final String DbName = "sonata";
    private final String SchemaName = "tpcc_scalar";

    private DataSourceProperties dataSourceProperties;

    public static String dumpFileImpl(int warehouses) {
        return "dumps/tpcc_pg_scalar_%d.sql".formatted(warehouses);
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
        command.add("--schema=" + SchemaName);
        command.add("--host=localhost");
        command.add("--file=" + dumpFile(warehouses));

        Map<String, String> env = Map.of("PGPASSWORD", dataSourceProperties.getPassword());
        CommandRunner.run("PostgreSQL dump", command, null, null, env);
    }

    public String dumpFile(int warehouses) {
        return dumpFileImpl(warehouses);
    }

}
