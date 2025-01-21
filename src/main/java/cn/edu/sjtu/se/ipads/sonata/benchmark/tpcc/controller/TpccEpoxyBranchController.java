package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy.TpccEpoxyBranchService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy.TpccEpoxyMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy.TpccEpoxyPgService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Payment;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@SuppressWarnings("unused")
public class TpccEpoxyBranchController {
    protected final TpccEpoxyBranchService service;

    public TpccEpoxyBranchController(TpccEpoxyBranchService service) {
        this.service = service;
    }

    @PostMapping("/init")
    public void init(int warehouses, boolean clearHistories) throws Exception {
        service.init(warehouses, clearHistories);
    }

    @PostMapping("/restore")
    public void restore(int warehouses) throws Exception {
        service.dropTables(warehouses);
        service.restore(warehouses);
    }

    @PostMapping("/reset-and-dump")
    public void resetAndDump(int warehouses) throws Exception {
        service.resetAndDump(warehouses);
    }

    @PostMapping("/dump")
    public void dump(int warehouses) throws Exception {
        service.dump(warehouses);
    }

    @PostMapping("/drop-tables")
    public void dropTable(int warehouses) {
        service.dropTables(warehouses);
    }

    @PostMapping("/new-order-prologue")
    public WithBranchResult<NewOrder.PrologueResult> newOrderPrologue(
            @RequestBody WithTxnContext<NewOrder.Context> req) {
        return service.newOrderPrologue(req);
    }

    @PostMapping("/new-order-remote")
    public WithBranchResult<List<OrderLine>> newOrderRemote(@RequestBody WithTxnContext<NewOrder.PartitionWork> req) {
        return service.newOrderRemote(req);
    }

    @PostMapping("/new-order-epilogue")
    public WithBranchResult<Void> newOrderEpilogue(@RequestBody WithTxnContext<NewOrder.NewOrderEndRequest> req) {
        return service.newOrderEpilogue(req);
    }

    @PostMapping("/payment-prologue")
    public WithBranchResult<Payment.Context> paymentPrologue(@RequestBody WithTxnContext<Payment.Context> req) {
        return service.paymentPrologue(req);
    }

    @PostMapping("/payment-remote")
    public WithBranchResult<Payment.Context> paymentRemote(@RequestBody WithTxnContext<Payment.Context> req) {
        return service.paymentRemote(req);
    }

    @PostMapping("/payment-epilogue")
    public WithBranchResult<Void> paymentEpilogue(@RequestBody WithTxnContext<Payment.Context> req) {
        return service.paymentEpilogue(req);
    }

    @PostMapping("/order-status")
    public WithBranchResult<Void> orderStatus(@RequestBody WithTxnContext<Integer> req) {
        return service.orderStatus(req);
    }

    @PostMapping("/delivery")
    public WithBranchResult<Void> delivery(@RequestBody WithTxnContext<Integer> req) {
        return service.delivery(req);
    }

    @PostMapping("/stock-level")
    public WithBranchResult<Void> stockLevel(@RequestBody WithTxnContext<Setup.Worker> req) {
        return service.stockLevel(req);
    }

    @RestController
    @RequestMapping("/tpcc/epoxy/mysql")
    public static class Mysql extends TpccEpoxyBranchController {

        public Mysql(TpccEpoxyMysqlService service) {
            super(service);
        }

    }

    @RestController
    @RequestMapping("/tpcc/epoxy/pg")
    public static class Pg extends TpccEpoxyBranchController {

        public Pg(TpccEpoxyPgService service) {
            super(service);
        }

        @PostMapping("/unit-of-work")
        public boolean epoxyWorkUnit(@RequestBody TpccRootController.WorkRequest request) {
            try {
                ((TpccEpoxyPgService) service).doWork(request.setup(), request.type());
                return true;
            } catch (GlobalTransactionRollbackException e) {
                return false;
            }
        }

    }
}
