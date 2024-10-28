package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.TicketRoutines;
import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Dumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Restorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.*;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
public abstract class TpccBranchService extends OutboundService {
    private final Loader loader;
    private final Dumper dumper;
    private final Restorer restorer;

    private final NewOrder newOrder;
    private final Payment payment;
    private final Delivery delivery;
    private final OrderStatus orderStatus;
    private final StockLevel stockLevel;

    private final TicketRoutines ticketRoutines;

    public TpccBranchService(Loader loader, Dumper dumper, Restorer restorer, DataSource dataSource, Tables tables) {
        this.loader = loader;
        this.dumper = dumper;
        this.restorer = restorer;
        this.newOrder = new NewOrder(tables, dataSource);
        this.payment = new Payment(tables, dataSource);
        this.delivery = new Delivery(tables, dataSource);
        this.orderStatus = new OrderStatus(tables, dataSource);
        this.stockLevel = new StockLevel(tables, dataSource);
        this.ticketRoutines = new TicketRoutines(dataSource);
    }

    public void init(int whCount, boolean clearHistories) throws Exception {
        loader.init(whCount, clearHistories);
    }

    public void restore(int whCount) throws IOException, InterruptedException {
        restorer.restore(whCount);
    }

    public void resetAndDump(int warehouses) throws Exception {
        loader.dropTables(warehouses);
        loader.init(warehouses, false);
        dumper.dump(warehouses);
    }

    public void dump(int warehouses) throws Exception {
        dumper.dump(warehouses);
    }

    public void dropTables(int warehouses) {
        loader.dropTables(warehouses);
    }

    public void doNewOrder(Setup setup, boolean localTxn, Long ts) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int remoteItemChance = setup.workload().remoteItemChance();
        int partitionId = cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.getPartitionId(warehouseId,
                numPartitions);

        if (ts != null) {
            ticketRoutines.takeTicket(partitionId, ts);
        }

        var context = NewOrder.makeContext(warehouseId, numWarehouses, numPartitions, remoteItemChance);
        var prologueResult = newOrder.prologue(context);
        if (context.partitionRemoteItems().isEmpty()) {
            newOrder.epilogue(context, prologueResult.partitionLocalOrderLines());
            return;
        }

        List<OrderLine> orderLines = prologueResult.partitionLocalOrderLines();

        for (var entry : context.partitionRemoteItems().entrySet()) {
            var work = new NewOrder.PartitionWork(warehouseId, context.districtId(), prologueResult.orderId(),
                    entry.getKey(), entry.getValue());

            boolean callPg = cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.atPg(work.partitionId(),
                    numPartitions, pgPercentage);
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            String url = callPg ? "/tpcc/pg/new-order-remote" : "/tpcc/mysql/new-order-remote";
            if (ts != null) {
                url += "-ticket";
            } else if (localTxn) {
                url += "-local-txn";
            }

            var typeRef = new ParameterizedTypeReference<Optional<List<OrderLine>>>() {
            };
            Optional<List<OrderLine>> remoteResult;
            if (ts != null) {
                var body = new WithTicket<>(ts, work);
                remoteResult = client.post().uri(url).body(body).retrieve().body(typeRef);
            } else {
                remoteResult = client.post().uri(url).body(work).retrieve().body(typeRef);
            }
            Objects.requireNonNull(remoteResult, "TPC-C new-order-remote response body unavailable");

            if (remoteResult.isEmpty()) {
                throw new GlobalTransactionRollbackException("New order abort due to remote order line failure");
            }
            orderLines.addAll(remoteResult.get());
        }

        newOrder.epilogue(context, orderLines);
    }

    public List<OrderLine> doNewOrderRemote(NewOrder.PartitionWork work, Long ts) {
        int partitionId = work.partitionId();
        int orderWarehouseId = work.orderWarehouseId();
        int orderDistrictId = work.orderDistrictId();
        int orderId = work.orderId();
        var items = work.warehouseItems();

        if (ts != null) {
            ticketRoutines.takeTicket(partitionId, ts);
        }

        return newOrder.handlePartitionItems(orderWarehouseId, orderDistrictId, orderId, items);
    }

    public void doPayment(Setup setup, boolean localTxn, Long ts) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.getPartitionId(warehouseId,
                numPartitions);

        if (ts != null) {
            ticketRoutines.takeTicket(partitionId, ts);
        }

        var context = Payment.makeContext(warehouseId, numWarehouses, numPartitions);
        int districtId = context.districtId;
        float paymentAmount = context.paymentAmount;
        int customerDistrictId = context.customerDistrictId;
        int customerWarehouseId = context.customerWarehouseId;
        int customerPartitionId = context.customerPartitionId;

        context = payment.prologue(context);

        CustomerFinder.Customer customer;
        if (context.isPartitionLocalCustomer()) {
            customer = payment.handleCustomer(customerWarehouseId, customerDistrictId, paymentAmount, warehouseId,
                    districtId);
        } else {
            var work = new Payment.RemoteWork(customerPartitionId, customerWarehouseId, customerDistrictId,
                    paymentAmount, warehouseId, districtId);
            boolean callPg = cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.atPg(work.customerPartitionId(),
                    numPartitions, pgPercentage);
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            String url = callPg ? "/tpcc/pg/payment-remote" : "/tpcc/mysql/payment-remote";
            if (ts != null) {
                url += "-ticket";
            } else if (localTxn) {
                url += "-local-txn";
            }

            Optional<CustomerFinder.Customer> customerResult;
            var typeRef = new ParameterizedTypeReference<Optional<CustomerFinder.Customer>>() {
            };
            if (ts != null) {
                var body = new WithTicket<>(ts, work);
                customerResult = client.post().uri(url).body(body).retrieve().body(typeRef);
                Objects.requireNonNull(customerResult, "TPC-C payment-remote response body unavailable");
            } else {
                customerResult = client.post().uri(url).body(work).retrieve().body(typeRef);
                Objects.requireNonNull(customerResult, "TPC-C payment-remote response body unavailable");
            }

            if (customerResult.isEmpty()) {
                throw new GlobalTransactionRollbackException("Payment abort due to remote customer failure");
            }
            customer = customerResult.get();
        }

        context.customerId = customer.c_id;
        payment.epilogue(context);
    }

    public CustomerFinder.Customer doPaymentRemote(Payment.RemoteWork work, Long ts) {
        int customerPartitionId = work.customerPartitionId();
        int customerWarehouseId = work.customerWarehouseId();
        int customerDistrictId = work.customerDistrictId();
        float paymentAmount = work.paymentAmount();
        int paymentWarehouseId = work.paymentWarehouseId();
        int paymentDistrictId = work.paymentDistrictId();

        if (ts != null) {
            ticketRoutines.takeTicket(customerPartitionId, ts);
        }

        return payment.handleCustomer(customerWarehouseId, customerDistrictId, paymentAmount, paymentWarehouseId,
                paymentDistrictId);
    }

    public void doOrderStatus(Setup setup) {
        orderStatus.run(setup.worker().warehouseId());
    }

    public void doDelivery(Setup setup) {
        delivery.run(setup.worker().warehouseId());
    }

    public void doStockLevel(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int lowerDistrictId = setup.worker().lowerDistrictId();
        int upperDistrictId = setup.worker().upperDistrictId();

        stockLevel.run(warehouseId, lowerDistrictId, upperDistrictId);
    }

    /*
    Since difference DB branches use difference transaction managers, local txns are implemented by actual subclasses.
     */

    public abstract void doNewOrderLocalTxn(Setup setup, Long ts);

    public abstract List<OrderLine> doNewOrderRemoteLocalTxn(NewOrder.PartitionWork work, Long ts);

    public abstract void doPaymentLocalTxn(Setup setup, Long ts);

    public abstract CustomerFinder.Customer doPaymentRemoteLocalTxn(Payment.RemoteWork work, Long ts);

    public abstract void doOrderStatusLocalTxn(Setup setup);

    public abstract void doDeliveryLocalTxn(Setup setup);

    public abstract void doStockLevelLocalTxn(Setup setup);

    /*
    For undocumented reasons, @GlobalTransactional must also be defined in concrete subclasses
     */

    public abstract void newOrderGlobalTxn(Setup setup, Long ts);

    public abstract void paymentGlobalTxn(Setup setup, Long ts);

}
