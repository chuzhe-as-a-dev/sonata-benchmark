package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.ddl.MysqlEpoxyDdl;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.MysqlTables;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
public class MysqlEpoxyLoader extends Loader {
    public MysqlEpoxyLoader(@Qualifier("mysqlDataSource") DataSource dataSource, MysqlTables tables, MysqlEpoxyDdl ddl) {
        super(dataSource, tables, ddl, true);
    }
}
