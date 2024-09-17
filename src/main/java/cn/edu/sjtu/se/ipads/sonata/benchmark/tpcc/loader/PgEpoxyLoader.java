package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.ddl.PgDdl;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.ddl.PgEpoxyDdl;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.PgTables;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
public class PgEpoxyLoader extends Loader {
    public PgEpoxyLoader(@Qualifier("pgDataSource") DataSource dataSource, PgTables tables, PgEpoxyDdl ddl) {
        super(dataSource, tables, ddl, true);
    }

    @Override
    protected void preInit() {
        jdbcClient.sql(PgEpoxyDdl.SCHEMA_DDL).update();
    }

}
