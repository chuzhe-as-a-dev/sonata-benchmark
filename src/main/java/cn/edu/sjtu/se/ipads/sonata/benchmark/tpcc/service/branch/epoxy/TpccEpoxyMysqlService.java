package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.MysqlEpoxyTables;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

@Service
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
public class TpccEpoxyMysqlService extends TpccEpoxyServiceBase {

    public TpccEpoxyMysqlService(@Qualifier("mysqlDataSource") DataSource dataSource,
            @Qualifier("mysqlTxManager") PlatformTransactionManager transactionManager, MysqlEpoxyTables tables) {
        super(transactionManager, dataSource, tables, DbType.MySQL);
    }
}
