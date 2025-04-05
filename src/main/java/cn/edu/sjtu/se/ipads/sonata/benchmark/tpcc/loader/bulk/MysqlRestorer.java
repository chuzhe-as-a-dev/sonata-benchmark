package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk;

import cn.edu.sjtu.se.ipads.sonata.benchmark.CommandRunner;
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
public abstract class MysqlRestorer implements Restorer {

    private final String DbName = "sonata";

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

        File inFile = new File(dumpFile(warehouses));
        CommandRunner.run("MySQL restore", command, inFile, null, Collections.emptyMap());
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

    @Component
    public static class Scalar extends MysqlRestorer {
        public String dumpFile(int warehouses) {
            return MysqlScalarDumper.dumpFileImpl(warehouses);
        }
    }

}
