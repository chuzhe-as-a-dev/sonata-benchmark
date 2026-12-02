package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

import cn.edu.sjtu.se.ipads.sonata.benchmark.CommandRunner;
import cn.edu.sjtu.se.ipads.sonata.benchmark.DatabaseEndpoint;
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
public abstract class PgRestorer implements Restorer {

    private final String DbName = "sonata";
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
        command.add("--set=ON_ERROR_STOP=on");
        command.add("--user=" + dataSourceProperties.getUsername());
        command.add("--dbname=" + DbName);
        DatabaseEndpoint endpoint = DatabaseEndpoint.from(dataSourceProperties, 5432);
        command.add("--host=" + endpoint.host());
        command.add("--port=" + endpoint.port());
        command.add("--file=" + dumpFile(warehouses));

        Map<String, String> env = Map.of("PGPASSWORD", dataSourceProperties.getPassword());
        CommandRunner.run("PostgreSQL restore", command, null, null, env);
    }

    @Component
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
    public static class Ordinary extends PgRestorer {
        public String dumpFile(int warehouses) {
            return PgDumper.Ordinary.dumpFileImpl(warehouses);
        }
    }

    @Component
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
    public static class Epoxy extends PgRestorer {
        public String dumpFile(int warehouses) {
            return PgDumper.Epoxy.dumpFileImpl(warehouses);
        }
    }

    @Component
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
    public static class Scalar extends PgRestorer {
        public String dumpFile(int warehouses) {
            return PgScalarDumper.dumpFileImpl(warehouses);
        }
    }

}
