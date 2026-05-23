package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.MysqlDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.MysqlRestorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.MysqlTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.CustomerFinder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Payment;
import org.apache.seata.spring.annotation.GlobalTransactional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.io.IOException;
import java.util.List;

@Service
public class TpccMysqlService extends TpccBranchService {

    private final JdbcClient jdbcClient;

    public TpccMysqlService(Loader.MysqlOrdinary loader, MysqlDumper.Ordinary dumper, MysqlRestorer.Ordinary restorer,
            @Qualifier("mysqlSeataDataSource") DataSource dataSource, MysqlTables tables) {
        super(loader, dumper, restorer, dataSource, tables);
        jdbcClient = JdbcClient.create(dataSource);
    }

    @Override
    public void init(int whCount, boolean clearHistories) throws Exception {
        super.init(whCount, clearHistories);

        // Unlike PG, MySQL does not have helpers, and it needs to purge binary logs as soon as possible, so we call it
        // for every init
        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);
    }

    @Override
    public void restore(int whCount) throws IOException, InterruptedException {
        super.restore(whCount);

        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);
    }

    @Override
    public void resetAndDump(int warehouses) throws Exception {
        super.resetAndDump(warehouses);

        Routines.cleanMysqlXaTxns(jdbcClient);
        Routines.cleanMysqlBinLogs(jdbcClient);
    }

    /*
     * @Transactional does not propagate up to parent classes, so we re-declare here. According to
     * https://github.com/spring-projects/spring-framework/issues/24291, this could be avoided with @TransactionConfig
     * in coming Spring 6.2.x.
     */

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doNewOrderLocalTxn(Setup setup, Long ts) {
        super.doNewOrder(setup, true, ts);
    }

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public List<OrderLine> doNewOrderRemoteLocalTxn(NewOrder.PartitionWork work, Long ts) {
        return super.doNewOrderRemote(work, ts);
    }

    // By spec, can be further broken down into 10 smaller transactions.
    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doPaymentLocalTxn(Setup setup, Long ts) {
        super.doPayment(setup, true, ts);
    }

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public CustomerFinder.Customer doPaymentRemoteLocalTxn(Payment.RemoteWork work, Long ts) {
        return super.doPaymentRemote(work, ts);
    }

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doOrderStatusLocalTxn(Setup setup) {
        super.doOrderStatus(setup);
    }

    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
    public void doDeliveryLocalTxn(Setup setup) {
        super.doDelivery(setup);
    }

    // By spec, can be further broken down into 10 smaller transactions.
    // By spec, can run as read committed, but it's unclear how this would affect other (global) transactions' isolation
    @Transactional(value = "mysqlSeataTxManager", isolation = Isolation.SERIALIZABLE)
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
