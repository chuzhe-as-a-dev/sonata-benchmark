package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.ddl.PgEpoxyDdl;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml.EpoxyDml;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.PgEpoxyTables;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
public class PgEpoxyLoader extends Loader {
    public PgEpoxyLoader(@Qualifier("pgDataSource") DataSource dataSource, PgEpoxyTables tables, PgEpoxyDdl ddl) {
        super(dataSource, tables, ddl, new EpoxyDml(tables));
    }

    @Override
    protected void preInit() {
        jdbcClient.sql(((PgEpoxyDdl) ddl).schema()).update();
    }

}
