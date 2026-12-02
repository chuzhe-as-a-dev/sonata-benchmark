package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithFullTicket;
import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptResult;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.TpccDatasetManagement;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.jdbc.TpccJdbcServiceBase;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.jdbc.TpccJdbcMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.jdbc.TpccJdbcPgService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Delivery;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Payment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.StockLevel;
import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.base.Outcomes.conclude;

@SuppressWarnings("unused")
public abstract class TpccJdbcControllerBase {
    protected final TpccJdbcServiceBase service;
    private final TpccDatasetManagement datasetManagement;

    protected TpccJdbcControllerBase(TpccJdbcServiceBase service, TpccDatasetManagement datasetManagement) {
        this.service = service;
        this.datasetManagement = datasetManagement;
    }

    @PostMapping("/control/init")
    public void init(int warehouses, boolean clearHistories) throws Exception {
        datasetManagement.init(warehouses, clearHistories);
    }

    @PostMapping("/control/restore")
    public void restore(int warehouses) throws Exception {
        datasetManagement.restore(warehouses);
    }

    @PostMapping("/control/reset-and-dump")
    public void resetAndDump(int warehouses) throws Exception {
        datasetManagement.resetAndDump(warehouses);
    }

    @PostMapping("/control/reset-and-dump-if-not-restorable")
    public void resetAndDumpIfNotRestorable(int warehouses) throws Exception {
        datasetManagement.restoreOrResetAndDump(warehouses);
    }

    @PostMapping("/control/dump")
    public void dump(int warehouses) throws Exception {
        datasetManagement.dump(warehouses);
    }

    @PostMapping("/control/drop-tables")
    public void dropTables(int warehouses) {
        datasetManagement.dropTables(warehouses);
    }

    @PostMapping("/new-order/{mode:no-txn|local-txn|global-txn}")
    public AttemptOutcome newOrder(@PathVariable String mode, @RequestBody TpccWorkRequest<NewOrder.Input> request) {
        return conclude(() -> {
            switch (mode) {
                case "no-txn" -> service.doNewOrder(request, Mode.NO_TXN, null);
                case "local-txn" -> service.doNewOrderLocalTxn(request, null);
                case "global-txn" -> service.newOrderGlobalTxn(request, null);
                default -> throw new IllegalStateException("Unexpected JDBC mode: " + mode);
            }
        });
    }

    @PostMapping("/new-order/ticket")
    public AttemptOutcome newOrderTicket(@RequestBody WithTicket<TpccWorkRequest<NewOrder.Input>> request) {
        return conclude(() -> service.newOrderGlobalTxn(request.wrapped(), request.ticket()));
    }

    @PostMapping("/new-order/remote/{mode:no-txn|local-txn|global-txn}")
    public AttemptResult<NewOrder.PartitionItemsResult> newOrderRemote(@PathVariable String mode,
            @RequestBody NewOrder.PartitionItemsInput input) {
        return switch (mode) {
            case "no-txn" -> conclude(() -> service.doNewOrderRemote(input, null));
            case "local-txn", "global-txn" -> conclude(() -> service.doNewOrderRemoteLocalTxn(input, null));
            default -> throw new IllegalStateException("Unexpected JDBC mode: " + mode);
        };
    }

    @PostMapping("/new-order/remote/ticket")
    public AttemptResult<NewOrder.PartitionItemsResult> newOrderRemoteTicket(
            @RequestBody WithFullTicket<NewOrder.PartitionItemsInput> request) {
        return conclude(() -> service.doNewOrderRemoteLocalTxn(request.wrapped(), request.ticket()));
    }

    @PostMapping("/payment/{mode:no-txn|local-txn|global-txn}")
    public AttemptOutcome payment(@PathVariable String mode, @RequestBody TpccWorkRequest<Payment.Input> request) {
        return conclude(() -> {
            switch (mode) {
                case "no-txn" -> service.doPayment(request, Mode.NO_TXN, null);
                case "local-txn" -> service.doPaymentLocalTxn(request, null);
                case "global-txn" -> service.paymentGlobalTxn(request, null);
                default -> throw new IllegalStateException("Unexpected JDBC mode: " + mode);
            }
        });
    }

    @PostMapping("/payment/ticket")
    public AttemptOutcome paymentTicket(@RequestBody WithTicket<TpccWorkRequest<Payment.Input>> request) {
        return conclude(() -> service.paymentGlobalTxn(request.wrapped(), request.ticket()));
    }

    @PostMapping("/payment/remote/{mode:no-txn|local-txn|global-txn}")
    public AttemptResult<Payment.CustomerHandlingResult> paymentRemote(@PathVariable String mode,
            @RequestBody Payment.CustomerHandlingInput input) {
        return switch (mode) {
            case "no-txn" -> conclude(() -> service.doPaymentRemote(input, null));
            case "local-txn", "global-txn" -> conclude(() -> service.doPaymentRemoteLocalTxn(input, null));
            default -> throw new IllegalStateException("Unexpected JDBC mode: " + mode);
        };
    }

    @PostMapping("/payment/remote/ticket")
    public AttemptResult<Payment.CustomerHandlingResult> paymentRemoteTicket(
            @RequestBody WithFullTicket<Payment.CustomerHandlingInput> request) {
        return conclude(() -> service.doPaymentRemoteLocalTxn(request.wrapped(), request.ticket()));
    }

    @PostMapping("/order-status/{mode:no-txn|local-txn|global-txn|ticket}")
    public AttemptOutcome orderStatus(@PathVariable String mode,
            @RequestBody TpccWorkRequest<OrderStatus.Input> request) {
        return conclude(() -> {
            if (mode.equals("no-txn")) {
                service.doOrderStatus(request);
            } else {
                service.doOrderStatusLocalTxn(request);
            }
        });
    }

    @PostMapping("/delivery/{mode:no-txn|local-txn|global-txn|ticket}")
    public AttemptOutcome delivery(@PathVariable String mode, @RequestBody TpccWorkRequest<Delivery.Input> request) {
        return conclude(() -> {
            if (mode.equals("no-txn")) {
                service.doDelivery(request);
            } else {
                service.doDeliveryLocalTxn(request);
            }
        });
    }

    @PostMapping("/stock-level/{mode:no-txn|local-txn|global-txn|ticket}")
    public AttemptOutcome stockLevel(@PathVariable String mode,
            @RequestBody TpccWorkRequest<StockLevel.Input> request) {
        return conclude(() -> {
            if (mode.equals("no-txn")) {
                service.doStockLevel(request);
            } else {
                service.doStockLevelLocalTxn(request);
            }
        });
    }

    @RestController
    @RequestMapping("/tpcc/jdbc/mysql")
    @ConditionalOnSonataRole(SonataRole.MYSQL_SERVICE)
    public static class Mysql extends TpccJdbcControllerBase {
        public Mysql(TpccJdbcMysqlService service, TpccDatasetManagement.MysqlOrdinary datasetManagement) {
            super(service, datasetManagement);
        }
    }

    @RestController
    @RequestMapping("/tpcc/jdbc/pg")
    @ConditionalOnSonataRole(SonataRole.PG_SERVICE)
    public static class Pg extends TpccJdbcControllerBase {
        public Pg(TpccJdbcPgService service, TpccDatasetManagement.PgOrdinary datasetManagement) {
            super(service, datasetManagement);
        }
    }
}
