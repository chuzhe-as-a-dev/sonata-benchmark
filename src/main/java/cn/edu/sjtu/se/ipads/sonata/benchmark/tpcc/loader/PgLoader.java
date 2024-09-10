package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.PgDdl;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.PgTables;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
public class PgLoader extends Loader {
    public PgLoader(@Qualifier("pgSeataDataSource") DataSource dataSource, PgTables tables, PgDdl ddl) {
        super(dataSource, tables, ddl);
    }

    @Override
    protected void preInit() {
        jdbcClient.sql(PgDdl.SCHEMA_DDL).update();
    }

    @Override
    protected void initCustomerIndex(int wId) {
        jdbcClient.sql(ddl.customerIdx(wId)).update();
    }

}
