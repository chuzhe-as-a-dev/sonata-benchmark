package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.jdbc;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.FullTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.MysqlTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Delivery;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.StockLevel;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Payment;
import org.apache.seata.spring.annotation.GlobalTransactional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;

@Service
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
public class TpccJdbcMysqlService extends TpccJdbcServiceBase {

    public TpccJdbcMysqlService(@Qualifier("mysqlSeataDataSource") DataSource dataSource, MysqlTables tables) {
        super(dataSource, tables);
    }

    /*
     * @Transactional does not propagate up to parent classes, so we re-declare here. According to
     * https://github.com/spring-projects/spring-framework/issues/24291, this could be avoided with @TransactionConfig
     * in coming Spring 6.2.x.
     */

    @Transactional(value = "mysqlSeataTxManager")
    public void doNewOrderLocalTxn(TpccWorkRequest<NewOrder.Input> request, Long ts) {
        super.doNewOrder(request, Mode.LOCAL_TXN, ts);
    }

    @Transactional(value = "mysqlSeataTxManager")
    public NewOrder.PartitionItemsResult doNewOrderRemoteLocalTxn(NewOrder.PartitionItemsInput input,
            FullTicket ticket) {
        return super.doNewOrderRemote(input, ticket);
    }

    // By spec, can be further broken down into 10 smaller transactions.
    @Transactional(value = "mysqlSeataTxManager")
    public void doPaymentLocalTxn(TpccWorkRequest<Payment.Input> request, Long ts) {
        super.doPayment(request, Mode.LOCAL_TXN, ts);
    }

    @Transactional(value = "mysqlSeataTxManager")
    public Payment.CustomerHandlingResult doPaymentRemoteLocalTxn(Payment.CustomerHandlingInput input,
            FullTicket ticket) {
        return super.doPaymentRemote(input, ticket);
    }

    @Transactional(value = "mysqlSeataTxManager")
    public void doOrderStatusLocalTxn(TpccWorkRequest<OrderStatus.Input> request) {
        super.doOrderStatus(request);
    }

    @Transactional(value = "mysqlSeataTxManager")
    public void doDeliveryLocalTxn(TpccWorkRequest<Delivery.Input> request) {
        super.doDelivery(request);
    }

    // By spec, can be further broken down into 10 smaller transactions.
    // By spec, can run as read committed, but it's unclear how this would affect other (global) transactions' isolation
    @Transactional(value = "mysqlSeataTxManager")
    public void doStockLevelLocalTxn(TpccWorkRequest<StockLevel.Input> request) {
        super.doStockLevel(request);
    }

    @GlobalTransactional
    @Transactional(value = "mysqlSeataTxManager")
    public void newOrderGlobalTxn(TpccWorkRequest<NewOrder.Input> request, Long ts) {
        super.doNewOrder(request, Mode.GLOBAL_TXN, ts);
    }

    @GlobalTransactional
    @Transactional(value = "mysqlSeataTxManager")
    public void paymentGlobalTxn(TpccWorkRequest<Payment.Input> request, Long ts) {
        super.doPayment(request, Mode.GLOBAL_TXN, ts);
    }

}
