package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.TablesMysql;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.Objects;

@Component
public class LoaderMysql extends LoaderBase {
    public LoaderMysql(@Qualifier("mysqlDataSource") DataSource mysqlDataSource, TablesMysql tableNamesMysql,
                       DdlsMysql ddlsMysql) {
        super(mysqlDataSource, tableNamesMysql, ddlsMysql);
    }

    @Override
    protected void initCustomerIndex() {
        try {
            jdbcClient.sql(ddls.customerIdx()).update();
        } catch (BadSqlGrammarException e) {
            // MySQL doesn't have `create index if not exists` so we manually catch the duplicate key error
            if (Objects.requireNonNull(e.getSQLException()).getErrorCode() != 1061) {
                throw e;
            }
        }
    }

    @Override
    protected String deleteExcessiveHistoriesStmt() {
        // language=MySQL
        return """
                with numbered_history as
                         (select h_c_id                                                                      as cid,
                                 h_c_d_id                                                                    as cdid,
                                 h_c_w_id                                                                    as cwid,
                                 ROW_NUMBER() over (partition by h_c_id, h_c_d_id, h_c_w_id order by h_data) as rn
                          from %s)
                delete h
                from %s h join numbered_history n
                where h.h_c_id = n.cid
                  and h.h_c_d_id = n.cdid
                  and h.h_c_w_id = n.cwid
                  and n.rn > 1""".formatted(tables.history(), tables.history());
    }
}
