package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.CommandRunner;
import cn.edu.sjtu.se.ipads.sonata.benchmark.DatabaseEndpoint;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Component
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
public class MicroScalarMysqlRestorer {

    private final DataSourceProperties dataSourceProperties;

    public MicroScalarMysqlRestorer(@Qualifier("mysqlProperties") DataSourceProperties dataSourceProperties) {
        this.dataSourceProperties = dataSourceProperties;
    }

    public void restore(int tables, int tableSize) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add("mysql");
        command.add("--user=" + dataSourceProperties.getUsername());
        command.add("--password=" + dataSourceProperties.getPassword());
        DatabaseEndpoint endpoint = DatabaseEndpoint.from(dataSourceProperties, 3306);
        command.add("--host=" + endpoint.host());
        command.add("--port=" + endpoint.port());

        File inFile = new File(MicroScalarMysqlDumper.dumpFileImpl(tables, tableSize));
        CommandRunner.run("MySQL restore", command, inFile, null, Collections.emptyMap());
    }
}
