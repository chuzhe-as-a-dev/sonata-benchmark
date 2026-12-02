package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

import cn.edu.sjtu.se.ipads.sonata.benchmark.CommandRunner;
import cn.edu.sjtu.se.ipads.sonata.benchmark.DatabaseEndpoint;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Slf4j
@Component
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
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
        DatabaseEndpoint endpoint = DatabaseEndpoint.from(dataSourceProperties, 3306);
        command.add("--host=" + endpoint.host());
        command.add("--port=" + endpoint.port());
        command.add("--no-tablespaces");
        command.add("--databases");
        command.add(DbName);

        File outFile = new File(dumpFileImpl(warehouses));
        CommandRunner.run("MySQL dump", command, null, outFile, Collections.emptyMap());
    }

    public String dumpFile(int warehouses) {
        return dumpFileImpl(warehouses);
    }

}
