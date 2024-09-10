package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.MysqlDdl;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.MysqlTables;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.Objects;

@Component
public class MysqlLoader extends Loader {
    public MysqlLoader(@Qualifier("mysqlSeataDataSource") DataSource dataSource, MysqlTables tables, MysqlDdl ddl) {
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

}
