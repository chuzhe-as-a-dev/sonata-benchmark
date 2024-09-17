package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.ddl.MysqlEpoxyDdl;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml.EpoxyDml;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.MysqlEpoxyTables;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
public class MysqlEpoxyLoader extends Loader {
    public MysqlEpoxyLoader(@Qualifier("mysqlDataSource") DataSource dataSource, MysqlEpoxyTables tables,
            MysqlEpoxyDdl ddl) {
        super(dataSource, tables, ddl, new EpoxyDml(tables));
    }
}
