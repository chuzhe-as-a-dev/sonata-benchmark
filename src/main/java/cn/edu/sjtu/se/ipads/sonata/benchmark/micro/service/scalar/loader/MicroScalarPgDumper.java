package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.CommandRunner;
import cn.edu.sjtu.se.ipads.sonata.benchmark.DatabaseEndpoint;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
public class MicroScalarPgDumper {

    private final String DbName = "sonata";
    private final String SchemaName = "micro_scalar";
    private final DataSourceProperties dataSourceProperties;

    public MicroScalarPgDumper(@Qualifier("pgProperties") DataSourceProperties dataSourceProperties) {
        this.dataSourceProperties = dataSourceProperties;
    }

    public static String dumpFileImpl(int tables, int tableSize) {
        return "dumps/micro_pg_scalar_%d_%d.sql".formatted(tables, tableSize);
    }

    public boolean isRestorable(int tables, int tableSize) {
        try {
            Path path = Path.of(dumpFileImpl(tables, tableSize));
            return Files.isRegularFile(path) && Files.size(path) > 0;
        } catch (IOException e) {
            return false;
        }
    }

    public void dump(int tables, int tableSize) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add("pg_dump");
        command.add("--user=" + dataSourceProperties.getUsername());
        command.add("--dbname=" + DbName);
        command.add("--schema=" + SchemaName);
        DatabaseEndpoint endpoint = DatabaseEndpoint.from(dataSourceProperties, 5432);
        command.add("--host=" + endpoint.host());
        command.add("--port=" + endpoint.port());
        command.add("--file=" + dumpFileImpl(tables, tableSize));

        Map<String, String> env = Map.of("PGPASSWORD", dataSourceProperties.getPassword());
        CommandRunner.run("PostgreSQL dump", command, null, null, env);
    }
}
