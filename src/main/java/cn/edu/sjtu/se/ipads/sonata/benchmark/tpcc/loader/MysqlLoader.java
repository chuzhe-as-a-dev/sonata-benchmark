package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.ddl.MysqlDdl;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml.OrdinaryDml;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.MysqlTables;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
public class MysqlLoader extends Loader {
    public MysqlLoader(@Qualifier("mysqlSeataDataSource") DataSource dataSource, MysqlTables tables, MysqlDdl ddl) {
        super(dataSource, tables, ddl, new OrdinaryDml(tables));
    }

}
