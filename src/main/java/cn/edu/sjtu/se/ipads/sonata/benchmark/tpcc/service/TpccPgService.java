package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.PgLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.PgTables;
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
public class TpccPgService extends TpccBranchService {

    public TpccPgService(PgLoader loader, @Qualifier("pgSeataDataSource") DataSource dataSource, PgTables tables) {
        super(loader, dataSource, tables);
        JdbcClient jdbcClient = JdbcClient.create(dataSource);

        // Aborting uncommitted prepared only here (not every time init is called), due to sharing helpers whose life
        // span exceeds individual transactions.
        SanityCheckers.pgInitCheck(jdbcClient);
    }

    @Override
    public void init(int whCount, boolean clearHistories) {
        super.init(whCount, clearHistories);
    }

    /*
     * @Transactional does not propagate up to parent classes, so we re-declare here. According to
     * https://github.com/spring-projects/spring-framework/issues/24291, this could be avoided with @TransactionConfig
     * in coming Spring 6.2.x.
     */

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public void doNewOrder(Distribution dist, Long ts) {
        super.doNewOrder(dist, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork remoteWork, Long ts) {
        return super.doNewOrderRemote(remoteWork, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public void doPayment(Distribution dist, Long ts) {
        super.doPayment(dist, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public CustomerFinder.Customer doPaymentRemote(Payment.RemoteWork remoteWork, Long ts) {
        return super.doPaymentRemote(remoteWork, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public void doOrderStatus(Distribution dist) {
        super.doOrderStatus(dist);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public void doDelivery(Distribution dist) {
        super.doDelivery(dist);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE, timeout = 5)
    public void doStockLevel(Distribution dist) {
        super.doStockLevel(dist);
    }
}
