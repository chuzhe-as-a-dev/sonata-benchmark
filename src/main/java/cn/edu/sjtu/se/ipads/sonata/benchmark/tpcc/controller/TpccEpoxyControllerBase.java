package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.TpccDatasetManagement;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy.TpccEpoxyServiceBase;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy.TpccEpoxyMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy.TpccEpoxyPgService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Delivery;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Payment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.StockLevel;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.base.Outcomes.conclude;



@SuppressWarnings("unused")
public abstract class TpccEpoxyControllerBase {
    protected final TpccEpoxyServiceBase service;
    private final TpccDatasetManagement datasetManagement;

    public TpccEpoxyControllerBase(TpccEpoxyServiceBase service, TpccDatasetManagement datasetManagement) {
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
    public void dropTable(int warehouses) {
        datasetManagement.dropTables(warehouses);
    }

    @PostMapping("/new-order/initial")
    public WithBranchResult<NewOrder.PrologueResult> newOrderHomeBranch(
            @RequestBody WithTxnContext<NewOrder.PrologueInput> req) {
        return service.newOrderHomeBranch(req);
    }

    @PostMapping("/new-order/remote")
    public WithBranchResult<NewOrder.PartitionItemsResult> newOrderRemote(
            @RequestBody WithTxnContext<NewOrder.PartitionItemsInput> req) {
        return service.newOrderRemote(req);
    }

    @PostMapping("/new-order/epilogue")
    public WithBranchResult<Void> newOrderEpilogue(@RequestBody WithTxnContext<NewOrder.EpilogueInput> req) {
        return service.newOrderEpilogue(req);
    }

    @PostMapping("/payment/initial")
    public WithBranchResult<Payment.PrologueResult> paymentHomeBranch(
            @RequestBody WithTxnContext<Payment.PrologueInput> req) {
        return service.paymentHomeBranch(req);
    }

    @PostMapping("/payment/remote")
    public WithBranchResult<Payment.CustomerHandlingResult> paymentRemote(
            @RequestBody WithTxnContext<Payment.CustomerHandlingInput> req) {
        return service.paymentRemote(req);
    }

    @PostMapping("/payment/epilogue")
    public WithBranchResult<Void> paymentEpilogue(@RequestBody WithTxnContext<Payment.EpilogueInput> req) {
        return service.paymentEpilogue(req);
    }

    @PostMapping("/order-status/initial")
    public WithBranchResult<Void> orderStatus(@RequestBody WithTxnContext<OrderStatus.Input> req) {
        return service.orderStatus(req);
    }

    @PostMapping("/delivery/initial")
    public WithBranchResult<Void> delivery(@RequestBody WithTxnContext<Delivery.Input> req) {
        return service.delivery(req);
    }

    @PostMapping("/stock-level/initial")
    public WithBranchResult<Void> stockLevel(@RequestBody WithTxnContext<StockLevel.Input> req) {
        return service.stockLevel(req);
    }

    @RestController
    @RequestMapping("/tpcc/epoxy/mysql")
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
    public static class Mysql extends TpccEpoxyControllerBase {

        public Mysql(TpccEpoxyMysqlService service, TpccDatasetManagement.MysqlEpoxy datasetManagement) {
            super(service, datasetManagement);
        }

    }

    @RestController
    @RequestMapping("/tpcc/epoxy/pg")
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
    public static class Pg extends TpccEpoxyControllerBase {
        public Pg(TpccEpoxyPgService service, TpccDatasetManagement.PgEpoxy datasetManagement) {
            super(service, datasetManagement);
        }

        @PostMapping("/new-order")
        public AttemptOutcome newOrder(@RequestBody TpccWorkRequest<NewOrder.Input> request) {
            return conclude(() -> ((TpccEpoxyPgService) service).doNewOrder(request));
        }

        @PostMapping("/payment")
        public AttemptOutcome payment(@RequestBody TpccWorkRequest<Payment.Input> request) {
            return conclude(() -> ((TpccEpoxyPgService) service).doPayment(request));
        }

        @PostMapping("/order-status")
        public AttemptOutcome orderStatusEntry(@RequestBody TpccWorkRequest<OrderStatus.Input> request) {
            return conclude(() -> ((TpccEpoxyPgService) service).doOrderStatus(request));
        }

        @PostMapping("/delivery")
        public AttemptOutcome deliveryEntry(@RequestBody TpccWorkRequest<Delivery.Input> request) {
            return conclude(() -> ((TpccEpoxyPgService) service).doDelivery(request));
        }

        @PostMapping("/stock-level")
        public AttemptOutcome stockLevelEntry(@RequestBody TpccWorkRequest<StockLevel.Input> request) {
            return conclude(() -> ((TpccEpoxyPgService) service).doStockLevel(request));
        }

    }

}
