package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.MindfulController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.TpccBranchService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.TpccGlobalTxnService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.TpccMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.TpccPgService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.CustomerFinder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Payment;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

@SuppressWarnings("unused")
public class TpccBranchController extends MindfulController {
    private final TpccBranchService branchService;
    private final TpccGlobalTxnService globalTxnService;

    public TpccBranchController(TpccBranchService service) {
        this.branchService = service;
        this.globalTxnService = new TpccGlobalTxnService(service);
    }

    @PostMapping("/init")
    public void init(int warehouses, boolean clearHistories) throws Exception {
        branchService.init(warehouses, clearHistories);
    }

    @PostMapping("/restore")
    public void restore(int warehouses) throws Exception {
        branchService.dropTables(warehouses);
        branchService.restore(warehouses);
    }

    @PostMapping("/reset-and-dump")
    public void resetAndDump(int warehouses) throws Exception {
        branchService.resetAndDump(warehouses);
    }

    @PostMapping("/dump")
    public void dump(int warehouses) throws Exception {
        branchService.dump(warehouses);
    }

    @PostMapping("/drop-tables")
    public void dropTables(int warehouses) {
        branchService.dropTables(warehouses);
    }

    /*
    APIs to run branches as plain operations, without any transactional coordination.
     */

    @PostMapping("/new-order")
    public boolean newOrder(@RequestBody Setup setup) {
        return invoke(() -> branchService.doNewOrder(setup, false, null));
    }

    @PostMapping("/new-order-remote")
    public Optional<List<OrderLine>> newOrderRemote(@RequestBody NewOrder.PartitionWork work) throws Exception {
        return invoke(() -> branchService.doNewOrderRemote(work, null));
    }

    @PostMapping("/payment")
    public boolean payment(@RequestBody Setup setup) {
        return invoke(() -> branchService.doPayment(setup, false, null));
    }

    @PostMapping("/payment-remote")
    public Optional<CustomerFinder.Customer> paymentRemote(@RequestBody Payment.RemoteWork work) throws Exception {
        return invoke(() -> branchService.doPaymentRemote(work, null));
    }

    @PostMapping("/order-status")
    public boolean orderStatus(@RequestBody Setup setup) {
        return invoke(() -> branchService.doOrderStatus(setup));
    }

    @PostMapping("/delivery")
    public boolean delivery(@RequestBody Setup setup) {
        return invoke(() -> branchService.doDelivery(setup));
    }

    @PostMapping("/stock-level")
    public boolean stockLevel(@RequestBody Setup setup) {
        return invoke(() -> branchService.doStockLevel(setup));
    }

    /*
    APIs for running branches as local transactions, could be called from a @GlobalTransactional method to form a
    XA-based multi-DB transactions.
     */

    @PostMapping("/new-order-local-txn")
    public boolean newOrderTxn(@RequestBody Setup setup) {
        return invoke(() -> branchService.doNewOrderTxn(setup, null));
    }

    @PostMapping("/new-order-remote-local-txn")
    public Optional<List<OrderLine>> newOrderRemoteTxn(@RequestBody NewOrder.PartitionWork work) throws Exception {
        return invoke(() -> branchService.doNewOrderRemoteTxn(work, null));
    }

    @PostMapping("/payment-local-txn")
    public boolean paymentTxn(@RequestBody Setup setup) {
        return invoke(() -> branchService.doPaymentTxn(setup, null));
    }

    @PostMapping("/payment-remote-local-txn")
    public Optional<CustomerFinder.Customer> paymentRemoteTxn(@RequestBody Payment.RemoteWork work) throws Exception {
        return invoke(() -> branchService.doPaymentRemoteTxn(work, null));
    }

    @PostMapping("/order-status-local-txn")
    public boolean orderStatusTxn(@RequestBody Setup setup) {
        return invoke(() -> branchService.doOrderStatusTxn(setup));
    }

    @PostMapping("/delivery-local-txn")
    public boolean deliveryTxn(@RequestBody Setup setup) {
        return invoke(() -> branchService.doDeliveryTxn(setup));
    }

    @PostMapping("/stock-level-local-txn")
    public boolean stockLevelTxn(@RequestBody Setup setup) {
        return invoke(() -> branchService.doStockLevelTxn(setup));
    }

    /*
    APIs for XA-based transactions (vanilla XA and Sonata)
     */

    @PostMapping("/new-order-global-txn")
    public boolean newOrderGlobalTxn(@RequestBody Setup setup) {
        return invoke(() -> globalTxnService.newOrder(setup, null));
    }

    @PostMapping("/payment-global-txn")
    public boolean paymentGlobalTxn(@RequestBody Setup setup) {
        return invoke(() -> globalTxnService.payment(setup, null));
    }

    /*
    APIs for Ticket methods, defined only for new-order and payment, since only multi-DB transactions need to include
    ticket operations.
     */

    @PostMapping("/new-order-ticket")
    public boolean newOrderTicket(@RequestBody TpccBranchService.WithTicket<Setup> dist) {
        return invoke(() -> globalTxnService.newOrder(dist.wrapped(), dist.ticket()));
    }

    @PostMapping("/new-order-remote-ticket")
    public Optional<List<OrderLine>> newOrderRemoteTicket(
            @RequestBody TpccBranchService.WithTicket<NewOrder.PartitionWork> workWithTicket) throws Exception {
        return invoke(() -> branchService.doNewOrderRemoteTxn(workWithTicket.wrapped(), workWithTicket.ticket()));
    }

    @PostMapping("/payment-ticket")
    public boolean paymentTicket(@RequestBody TpccBranchService.WithTicket<Setup> dist) {
        return invoke(() -> globalTxnService.payment(dist.wrapped(), dist.ticket()));
    }

    @PostMapping("/payment-remote-ticket")
    public Optional<CustomerFinder.Customer> paymentRemoteTicket(
            @RequestBody TpccBranchService.WithTicket<Payment.RemoteWork> work) throws Exception {
        return invoke(() -> branchService.doPaymentRemoteTxn(work.wrapped(), work.ticket()));
    }

    /*
    Actual controllers
     */

    @RestController
    @RequestMapping("/tpcc/mysql")
    public static class TpccMysqlController extends TpccBranchController {
        public TpccMysqlController(TpccMysqlService service) {
            super(service);
        }
    }

    @RestController
    @RequestMapping("/tpcc/pg")
    public static class TpccPgController extends TpccBranchController {
        public TpccPgController(TpccPgService service) {
            super(service);
        }
    }
}
