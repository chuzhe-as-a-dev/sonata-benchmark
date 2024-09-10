package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.MysqlLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.MysqlTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.CustomerFinder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Payment;
import cn.edu.sjtu.se.ipads.sonata.util.SanityCheckers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.List;

@Service
public class TpccMysqlService extends TpccBranchService {

    private final JdbcClient jdbcClient;

    public TpccMysqlService(MysqlLoader loader, @Qualifier("mysqlSeataDataSource") DataSource dataSource,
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

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public void doNewOrder(Distribution dist, Long ts) {
        super.doNewOrder(dist, ts);
    }

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork remoteWork, Long ts) {
        return super.doNewOrderRemote(remoteWork, ts);
    }

    // By spec, can be further broken down into 10 smaller transactions.
    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public void doPayment(Distribution dist, Long ts) {
        super.doPayment(dist, ts);
    }

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public CustomerFinder.Customer doPaymentRemote(Payment.RemoteWork remoteWork, Long ts) {
        return super.doPaymentRemote(remoteWork, ts);
    }

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public void doOrderStatus(Distribution dist) {
        super.doOrderStatus(dist);
    }

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public void doDelivery(Distribution dist) {
        super.doDelivery(dist);
    }

    // By spec, can be further broken down into 10 smaller transactions.
    // By spec, can run as read committed, but it's unclear how this would affect other (global) transactions' isolation
    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public void doStockLevel(Distribution dist) {
        super.doStockLevel(dist);
    }
}
