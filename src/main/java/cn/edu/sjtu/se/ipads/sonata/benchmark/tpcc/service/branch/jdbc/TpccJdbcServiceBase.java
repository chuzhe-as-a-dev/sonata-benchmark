package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.jdbc;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.FullTicket;
import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.TicketRoutines;
import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithFullTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptResult;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc.JdbcDelivery;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc.JdbcNewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc.JdbcOrderStatus;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc.JdbcPayment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc.JdbcStockLevel;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Delivery;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Payment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.StockLevel;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.util.List;
import java.util.Objects;

@Slf4j
public abstract class TpccJdbcServiceBase extends OutboundService {
    private final JdbcNewOrder newOrder;
    private final JdbcPayment payment;
    private final JdbcDelivery delivery;
    private final JdbcOrderStatus orderStatus;
    private final JdbcStockLevel stockLevel;

    private final TicketRoutines ticketRoutines;

    public TpccJdbcServiceBase(DataSource dataSource, Tables tables) {
        this.newOrder = new JdbcNewOrder(tables, dataSource);
        this.payment = new JdbcPayment(tables, dataSource);
        this.delivery = new JdbcDelivery(tables, dataSource);
        this.orderStatus = new JdbcOrderStatus(tables, dataSource);
        this.stockLevel = new JdbcStockLevel(tables, dataSource);
        this.ticketRoutines = new TicketRoutines(dataSource);
    }

    public void doNewOrder(TpccWorkRequest<NewOrder.Input> request, Mode mode, Long ts) {
        int warehouseId = request.input().warehouseId();
        int numPartitions = request.numPartitions();
        int pgPercentage = request.pgPercentage();
        int partitionId = cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.getPartitionId(warehouseId,
                numPartitions);

        if (ts != null) {
            ticketRoutines.takeTicket(partitionId, ts);
        }

        NewOrder.Input input = request.input();
        NewOrder.PrologueInput prologueInput = NewOrder.makePrologueInput(input);
        NewOrder.PrologueResult result = newOrder.prologue(prologueInput);
        if (!prologueInput.hasPartitionRemoteItems()) {
            newOrder.epilogue(new NewOrder.EpilogueInput(warehouseId, result.partitionLocalOrderLines()));
            return;
        }

        List<OrderLine> orderLines = result.partitionLocalOrderLines();

        for (NewOrder.PartitionItemsWork partitionItemsWork
                : NewOrder.makePartitionItemsWork(input, result.orderId())) {
            NewOrder.PartitionItemsInput partitionItemsInput = partitionItemsWork.input();
            boolean callPg = cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.atPg(
                    partitionItemsWork.partitionId(),
                    numPartitions, pgPercentage);
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            String database = callPg ? "pg" : "mysql";
            String execution = ts != null ? "ticket" : modePath(mode);
            String url = "/tpcc/jdbc/%s/new-order/remote/%s".formatted(database, execution);

            var typeRef = new ParameterizedTypeReference<AttemptResult<NewOrder.PartitionItemsResult>>() {
            };
            AttemptResult<NewOrder.PartitionItemsResult> partitionItemsResult;
            if (ts != null) {
                var body = new WithFullTicket<>(new FullTicket(partitionItemsWork.partitionId(), ts),
                        partitionItemsInput);
                partitionItemsResult = client.post().uri(url).body(body).retrieve().body(typeRef);
            } else {
                partitionItemsResult = client.post().uri(url).body(partitionItemsInput).retrieve().body(typeRef);
            }
            Objects.requireNonNull(partitionItemsResult, "TPC-C new-order-remote response body unavailable");

            if (partitionItemsResult.outcome() != AttemptOutcome.SUCCESS) {
                throw new GlobalTransactionRollbackException(partitionItemsResult.outcome(),
                        "New order abort due to remote order line failure");
            }
            orderLines.addAll(partitionItemsResult.value().orderLines());
        }

        newOrder.epilogue(new NewOrder.EpilogueInput(warehouseId, orderLines));
    }

    public NewOrder.PartitionItemsResult doNewOrderRemote(NewOrder.PartitionItemsInput input, FullTicket ticket) {
        if (ticket != null) {
            ticketRoutines.takeTicket(ticket.partitionId(), ticket.timestamp());
        }

        return new NewOrder.PartitionItemsResult(newOrder.handlePartitionItems(input.orderWarehouseId(),
                input.orderDistrictId(), input.orderId(), input.warehouseItems()));
    }

    public void doPayment(TpccWorkRequest<Payment.Input> request, Mode mode, Long ts) {
        int warehouseId = request.input().warehouseId();
        int numPartitions = request.numPartitions();
        int pgPercentage = request.pgPercentage();
        int partitionId = cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.getPartitionId(warehouseId,
                numPartitions);

        if (ts != null) {
            ticketRoutines.takeTicket(partitionId, ts);
        }

        Payment.PrologueInput input = Payment.makePrologueInput(request.input(), numPartitions);
        Payment.PrologueResult result = payment.prologue(input);
        Payment.CustomerHandlingInput customerHandlingInput = Payment.makeCustomerHandlingInput(input);
        Payment.CustomerHandlingResult customerHandlingResult = result.partitionLocalCustomerResult();
        if (!input.partitionLocalCustomer()) {
            boolean callPg = cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.atPg(
                    input.customerPartitionId(),
                    numPartitions, pgPercentage);
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            String database = callPg ? "pg" : "mysql";
            String execution = ts != null ? "ticket" : modePath(mode);
            String url = "/tpcc/jdbc/%s/payment/remote/%s".formatted(database, execution);

            AttemptResult<Payment.CustomerHandlingResult> customerHandlingResponse;
            var typeRef = new ParameterizedTypeReference<AttemptResult<Payment.CustomerHandlingResult>>() {
            };
            if (ts != null) {
                var body = new WithFullTicket<>(new FullTicket(input.customerPartitionId(), ts),
                        customerHandlingInput);
                customerHandlingResponse = client.post().uri(url).body(body).retrieve().body(typeRef);
                Objects.requireNonNull(customerHandlingResponse, "TPC-C payment-remote response body unavailable");
            } else {
                customerHandlingResponse = client.post().uri(url).body(customerHandlingInput).retrieve().body(typeRef);
                Objects.requireNonNull(customerHandlingResponse, "TPC-C payment-remote response body unavailable");
            }

            if (customerHandlingResponse.outcome() != AttemptOutcome.SUCCESS) {
                throw new GlobalTransactionRollbackException(customerHandlingResponse.outcome(),
                        "Payment abort due to remote customer failure");
            }
            customerHandlingResult = customerHandlingResponse.value();
        }

        payment.epilogue(Payment.makeEpilogueInput(input, result, customerHandlingResult));
    }

    public Payment.CustomerHandlingResult doPaymentRemote(Payment.CustomerHandlingInput input, FullTicket ticket) {
        if (ticket != null) {
            ticketRoutines.takeTicket(ticket.partitionId(), ticket.timestamp());
        }

        return payment.handleCustomer(input);
    }

    public void doOrderStatus(TpccWorkRequest<OrderStatus.Input> request) {
        orderStatus.run(request.input());
    }

    public void doDelivery(TpccWorkRequest<Delivery.Input> request) {
        delivery.run(request.input());
    }

    public void doStockLevel(TpccWorkRequest<StockLevel.Input> request) {
        stockLevel.run(request.input());
    }

    private String modePath(Mode mode) {
        return switch (mode) {
            case NO_TXN -> "no-txn";
            case LOCAL_TXN -> "local-txn";
            case GLOBAL_TXN -> "global-txn";
            default -> throw new IllegalStateException("Unexpected JDBC mode: " + mode);
        };
    }

    /*
    Since difference DB branches use difference transaction managers, local txns are implemented by actual subclasses.
     */

    public abstract void doNewOrderLocalTxn(TpccWorkRequest<NewOrder.Input> request, Long ts);

    public abstract NewOrder.PartitionItemsResult doNewOrderRemoteLocalTxn(NewOrder.PartitionItemsInput input,
            FullTicket ticket);

    public abstract void doPaymentLocalTxn(TpccWorkRequest<Payment.Input> request, Long ts);

    public abstract Payment.CustomerHandlingResult doPaymentRemoteLocalTxn(Payment.CustomerHandlingInput input,
            FullTicket ticket);

    public abstract void doOrderStatusLocalTxn(TpccWorkRequest<OrderStatus.Input> request);

    public abstract void doDeliveryLocalTxn(TpccWorkRequest<Delivery.Input> request);

    public abstract void doStockLevelLocalTxn(TpccWorkRequest<StockLevel.Input> request);

    /*
    For undocumented reasons, @GlobalTransactional must also be defined in concrete subclasses
     */

    public abstract void newOrderGlobalTxn(TpccWorkRequest<NewOrder.Input> request, Long ts);

    public abstract void paymentGlobalTxn(TpccWorkRequest<Payment.Input> request, Long ts);

}
