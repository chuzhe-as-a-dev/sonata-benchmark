package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.CommandRunner;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class MicroScalarPgRestorer {

    private final String DbName = "sonata";
    private final DataSourceProperties dataSourceProperties;

    public MicroScalarPgRestorer(@Qualifier("pgProperties") DataSourceProperties dataSourceProperties) {
        this.dataSourceProperties = dataSourceProperties;
    }

    public void restore(int tables, int tableSize) throws IOException, InterruptedException {
        // pg_restore -U username -d database_name -F c tables_dump.dump
        List<String> command = new ArrayList<>();
        command.add("psql");
        command.add("--user=" + dataSourceProperties.getUsername());
        command.add("--dbname=" + DbName);
        command.add("--host=localhost");
        command.add("--file=" + MicroScalarPgDumper.dumpFileImpl(tables, tableSize));

        Map<String, String> env = Map.of("PGPASSWORD", dataSourceProperties.getPassword());
        CommandRunner.run("PostgreSQL restore", command, null, null, env);
    }

}
