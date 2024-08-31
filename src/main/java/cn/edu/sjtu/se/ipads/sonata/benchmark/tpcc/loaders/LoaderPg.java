package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.TablesPg;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
public class LoaderPg extends LoaderBase {
    public LoaderPg(@Qualifier("pgDataSource") DataSource pgDataSource, TablesPg tableNamesPg, DdlsPg ddlsPg) {
        super(pgDataSource, tableNamesPg, ddlsPg);
    }

    @Override
    protected void preInit() {
        jdbcClient.sql(DdlsPg.SCHEMA_DDL).update();
    }

    @Override
    protected void initCustomerIndex() {
        jdbcClient.sql(ddls.customerIdx()).update();
    }

    @Override
    protected String deleteExcessiveHistoriesStmt() {
        // language=PostgreSQL
        return """
                with numbered_history as
                         (select h_c_id                                                                      as cid,
                                 h_c_d_id                                                                    as cdid,
                                 h_c_w_id                                                                    as cwid,
                                 row_number() over (partition by h_c_id, h_c_d_id, h_c_w_id order by h_data) as rn
                          from %s)
                delete
                from %s h
                where exists(select 1
                             from numbered_history n
                             where h.h_c_id = n.cid
                               and h.h_c_d_id = n.cdid
                               and h.h_c_w_id = n.cwid
                               and n.rn > 1)""".formatted(tables.history(), tables.history());
    }


}
