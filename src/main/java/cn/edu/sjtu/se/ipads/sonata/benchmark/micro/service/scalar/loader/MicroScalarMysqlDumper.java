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
public class MicroScalarMysqlDumper {

    private final String DbName = "micro_scalar";
    private final DataSourceProperties dataSourceProperties;


    protected MicroScalarMysqlDumper(@Qualifier("mysqlProperties") DataSourceProperties dataSourceProperties) {
        this.dataSourceProperties = dataSourceProperties;
    }

    public static String dumpFileImpl(int tables, int tableSize) {
        return "dumps/micro_mysql_scalar_%d_%d.sql".formatted(tables, tableSize);
    }

    public boolean isRestorable(int tables, int tableSize) {
        File file = new File(dumpFileImpl(tables, tableSize));
        return file.isFile() && file.length() > 0;
    }

    public void dump(int tables, int tableSize) throws IOException, InterruptedException {
        // Construct the mysqldump command
        List<String> command = new ArrayList<>();
        command.add("mysqldump");
        command.add("--user=" + dataSourceProperties.getUsername());
        command.add("--password=" + dataSourceProperties.getPassword());
        DatabaseEndpoint endpoint = DatabaseEndpoint.from(dataSourceProperties, 3306);
        command.add("--host=" + endpoint.host());
        command.add("--port=" + endpoint.port());
        command.add("--no-tablespaces");
        command.add("--databases");
        command.add(DbName);

        File outFile = new File(dumpFileImpl(tables, tableSize));
        CommandRunner.run("MySQL dump", command, null, outFile, Collections.emptyMap());
    }
}
