package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgRestorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.PgTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.CustomerFinder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Payment;
import cn.edu.sjtu.se.ipads.sonata.util.Routines;
import io.seata.spring.annotation.GlobalTransactional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.List;

@Service
public class TpccPgService extends TpccBranchService {

    public TpccPgService(Loader.PgOrdinary loader, PgDumper.Ordinary dumper, PgRestorer.Ordinary restorer,
            @Qualifier("pgSeataDataSource") DataSource dataSource, PgTables tables) {
        super(loader, dumper, restorer, dataSource, tables);
        JdbcClient jdbcClient = JdbcClient.create(dataSource);

        // Aborting uncommitted prepared only here (not every time init is called), due to sharing helpers whose life
        // span exceeds individual transactions.
        Routines.cleanPgXaTxns(jdbcClient);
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
    public void doNewOrderLocalTxn(Setup setup, Long ts) {
        super.doNewOrder(setup, true, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public List<OrderLine> doNewOrderRemoteLocalTxn(NewOrder.PartitionWork work, Long ts) {
        return super.doNewOrderRemote(work, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doPaymentLocalTxn(Setup setup, Long ts) {
        super.doPayment(setup, true, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public CustomerFinder.Customer doPaymentRemoteLocalTxn(Payment.RemoteWork work, Long ts) {
        return super.doPaymentRemote(work, ts);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doOrderStatusLocalTxn(Setup setup) {
        super.doOrderStatus(setup);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doDeliveryLocalTxn(Setup setup) {
        super.doDelivery(setup);
    }

    @Transactional(value = "pgSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doStockLevelLocalTxn(Setup setup) {
        super.doStockLevel(setup);
    }

    @GlobalTransactional(timeoutMills = 10000)
    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void newOrderGlobalTxn(Setup setup, Long ts) {
        super.doNewOrder(setup, true, ts);
    }

    @GlobalTransactional(timeoutMills = 10000)
    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void paymentGlobalTxn(Setup setup, Long ts) {
        super.doPayment(setup, true, ts);
    }

}
