package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.MysqlTables;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.Objects;

@Component
public class MysqlLoader extends Loader {
    public MysqlLoader(@Qualifier("mysqlDataSource") DataSource dataSource, MysqlTables tables, MysqlDdl ddl) {
        super(dataSource, tables, ddl);
    }

    @Override
    protected void initCustomerIndex(int wId) {
        try {
            jdbcClient.sql(ddl.customerIdx(wId)).update();
        } catch (BadSqlGrammarException e) {
            // MySQL doesn't have `create index if not exists` so we manually catch the duplicate key error
            if (Objects.requireNonNull(e.getSQLException()).getErrorCode() != 1061) {
                throw e;
            }
        }
    }

    @Override
    protected String deleteExcessiveHistoriesStmt(int wId) {
        // We assume that (c_id, c_d_id, c_w_id, date) uniques identifies a history record. It's not canonically
        // guaranteed but practically true.
        // language=MySQL
        return """
                with numbered_history as
                         (select h_c_id                                                                      as cid,
                                 h_c_d_id                                                                    as cdid,
                                 h_c_w_id                                                                    as cwid,
                                 h_date                                                                      as date,
                                 ROW_NUMBER() over (partition by h_c_id, h_c_d_id, h_c_w_id order by h_date) as rn
                          from %s_%d)
                delete h
                from %s_%d h join numbered_history n
                where h.h_c_id = n.cid
                  and h.h_c_d_id = n.cdid
                  and h.h_c_w_id = n.cwid
                  and h.h_date = n.date
                  and n.rn > 1""".formatted(tables.history(), wId, tables.history(), wId);
    }
}
