package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.PgLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.PgTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.CustomerFinder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Payment;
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
    public void init(int whCount, boolean clearHistories) throws Exception {
        super.init(whCount, clearHistories);
    }

    /*
     * @Transactional does not propagate up to parent classes, so we re-declare here. According to
     * https://github.com/spring-projects/spring-framework/issues/24291, this could be avoided with @TransactionConfig
     * in coming Spring 6.2.x.
     */

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doNewOrder(Setup setup, Long ts) {
        super.doNewOrder(setup, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork remoteWork, Long ts) {
        return super.doNewOrderRemote(remoteWork, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doPayment(Setup setup, Long ts) {
        super.doPayment(setup, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public CustomerFinder.Customer doPaymentRemote(Payment.RemoteWork remoteWork, Long ts) {
        return super.doPaymentRemote(remoteWork, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doOrderStatus(Setup setup) {
        super.doOrderStatus(setup);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doDelivery(Setup setup) {
        super.doDelivery(setup);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doStockLevel(Setup setup) {
        super.doStockLevel(setup);
    }
}
