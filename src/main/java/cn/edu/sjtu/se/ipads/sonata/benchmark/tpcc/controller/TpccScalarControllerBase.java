package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithTxnId;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptResult;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.TpccScalarDatasetManagement;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar.TpccScalarServiceBase;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar.TpccScalarMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar.TpccScalarPgService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Delivery;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Payment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.StockLevel;
import com.scalar.db.schemaloader.SchemaLoaderException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.base.Outcomes.conclude;



@SuppressWarnings("unused")
public abstract class TpccScalarControllerBase {

    protected final TpccScalarServiceBase service;
    private final TpccScalarDatasetManagement datasetManagement;

    public TpccScalarControllerBase(TpccScalarServiceBase service, TpccScalarDatasetManagement datasetManagement) {
        this.service = service;
        this.datasetManagement = datasetManagement;
    }

    @PostMapping("/control/init")
    public void init(int warehouses, boolean skipItemLoad, int concurrency) throws Exception {
        datasetManagement.init(warehouses, skipItemLoad, concurrency);
    }

    @PostMapping("/control/restore")
    public void restore(int warehouses) throws Exception {
        datasetManagement.restore(warehouses);
    }

    @PostMapping("/control/reset-and-dump")
    public void resetAndDump(int warehouses, boolean skipItemLoad, int concurrency) throws Exception {
        datasetManagement.resetAndDump(warehouses, skipItemLoad, concurrency);
    }

    @PostMapping("/control/reset-and-dump-if-not-restorable")
    public void resetAndDumpIfNotRestorable(int warehouses, boolean skipItemLoad, int concurrency) throws Exception {
        datasetManagement.restoreOrResetAndDump(warehouses, skipItemLoad, concurrency);
    }

    @PostMapping("/control/dump")
    public void dump(int warehouses) throws Exception {
        datasetManagement.dump(warehouses);
    }

    @PostMapping("/control/drop-tables")
    public void dropTable() throws SchemaLoaderException {
        datasetManagement.clearTables();
    }

    @PostMapping("/new-order/remote")
    public AttemptResult<NewOrder.PartitionItemsResult> newOrderRemote(
            @RequestBody WithTxnId<NewOrder.PartitionItemsInput> req) {
        return service.newOrderRemote(req);
    }

    @PostMapping("/payment/remote")
    public AttemptResult<Payment.CustomerHandlingResult> paymentRemote(
            @RequestBody WithTxnId<Payment.CustomerHandlingInput> req) {
        return service.paymentRemote(req);
    }

    @PostMapping("/new-order")
    public AttemptOutcome newOrder(@RequestBody TpccWorkRequest<NewOrder.Input> request) {
        return conclude(() -> service.doNewOrder(request));
    }

    @PostMapping("/payment")
    public AttemptOutcome payment(@RequestBody TpccWorkRequest<Payment.Input> request) {
        return conclude(() -> service.doPayment(request));
    }

    @PostMapping("/order-status")
    public AttemptOutcome orderStatusEntry(@RequestBody TpccWorkRequest<OrderStatus.Input> request) {
        return conclude(() -> service.doOrderStatus(request));
    }

    @PostMapping("/delivery")
    public AttemptOutcome deliveryEntry(@RequestBody TpccWorkRequest<Delivery.Input> request) {
        return conclude(() -> service.doDelivery(request));
    }

    @PostMapping("/stock-level")
    public AttemptOutcome stockLevelEntry(@RequestBody TpccWorkRequest<StockLevel.Input> request) {
        return conclude(() -> service.doStockLevel(request));
    }

    @RestController
    @RequestMapping("/tpcc/scalar/mysql")
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
    public static class Mysql extends TpccScalarControllerBase {

        public Mysql(TpccScalarMysqlService service, TpccScalarDatasetManagement.Mysql datasetManagement) {
            super(service, datasetManagement);
        }

    }

    @RestController
    @RequestMapping("/tpcc/scalar/pg")
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
    public static class Pg extends TpccScalarControllerBase {

        public Pg(TpccScalarPgService service, TpccScalarDatasetManagement.Pg datasetManagement) {
            super(service, datasetManagement);
        }

    }

}
