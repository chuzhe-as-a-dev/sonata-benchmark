package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.PgTables;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
public class PgLoader extends Loader {
    public PgLoader(@Qualifier("pgDataSource") DataSource dataSource, PgTables tables, PgDdl ddl) {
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

    @Override
    protected String deleteExcessiveHistoriesStmt(int wId) {
        // We assume that (c_id, c_d_id, c_w_id, date) uniques identifies a history record. It's not canonically
        // guaranteed but practically true.
        // language=PostgreSQL
        return """
                with numbered_history as
                         (select h_c_id                                                                      as cid,
                                 h_c_d_id                                                                    as cdid,
                                 h_c_w_id                                                                    as cwid,
                                 h_date                                                                      as date,
                                 row_number() over (partition by h_c_id, h_c_d_id, h_c_w_id order by h_date) as rn
                          from %s_%d)
                delete
                from %s_%d h
                where exists(select 1
                             from numbered_history n
                             where h.h_c_id = n.cid
                               and h.h_c_d_id = n.cdid
                               and h.h_c_w_id = n.cwid
                               and h.h_date = n.date
                               and n.rn > 1)""".formatted(tables.history(), wId, tables.history(), wId);
    }
}
