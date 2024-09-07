package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.services;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.MysqlLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.MysqlTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.utils.SanityCheckers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.List;

@Service
public class TpccMysqlBranchService extends TpccBranchService {

    private final JdbcClient jdbcClient;

    public TpccMysqlBranchService(MysqlLoader loader, @Qualifier("mysqlDataSource") DataSource dataSource,
                                  MysqlTables tables) {
        super(loader, dataSource, tables);
        jdbcClient = JdbcClient.create(dataSource);
    }

    @Override
    public void init(int whCount, boolean clearHistories) {
        super.init(whCount, clearHistories);

        // Unlike PG, MySQL does not have helpers, and it needs to purge binary logs as soon as possible, so we call it
        // for every init
        SanityCheckers.mysqlInitCheck(jdbcClient);
    }

    /*
     * @Transactional does not propagate up to parent classes, so we re-declare here. According to
     * https://github.com/spring-projects/spring-framework/issues/24291, this could be avoided with @TransactionConfig
     * in coming Spring 6.2.x.
     */

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void doNewOrder(Distribution dist) {
        super.doNewOrder(dist);
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork remoteWork) {
        return super.doNewOrderRemote(remoteWork);
    }

    // By spec, can be further broken down into 10 smaller transactions.
    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void doPayment(Distribution dist) {
        super.doPayment(dist);
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void doOrderStatus(Distribution dist) {
        super.doOrderStatus(dist);
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void doDelivery(Distribution dist) {
        super.doDelivery(dist);
    }

    // By spec, can be further broken down into 10 smaller transactions.
    // By spec, can run as read committed, but it's unclear how this would affect other (global) transactions' isolation
    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void doStockLevel(Distribution dist) {
        super.doStockLevel(dist);
    }
}
