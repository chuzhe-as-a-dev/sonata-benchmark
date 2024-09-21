package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.MindfulController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.TpccBranchService;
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
    private final TpccBranchService service;

    public TpccBranchController(TpccBranchService service) {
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
    public void dropTables(int warehouses) {
        service.dropTables(warehouses);
    }

    /*
    APIs to run branches as plain operations, without any transactional coordination.
     */

    @PostMapping("/new-order")
    public boolean newOrder(@RequestBody Setup setup) {
        return invoke(() -> service.doNewOrder(setup, false, null));
    }

    @PostMapping("/new-order-remote")
    public Optional<List<OrderLine>> newOrderRemote(@RequestBody NewOrder.PartitionWork work) throws Exception {
        return invoke(() -> service.doNewOrderRemote(work, null));
    }

    @PostMapping("/payment")
    public boolean payment(@RequestBody Setup setup) {
        return invoke(() -> service.doPayment(setup, false, null));
    }

    @PostMapping("/payment-remote")
    public Optional<CustomerFinder.Customer> paymentRemote(@RequestBody Payment.RemoteWork work) throws Exception {
        return invoke(() -> service.doPaymentRemote(work, null));
    }

    @PostMapping("/order-status")
    public boolean orderStatus(@RequestBody Setup setup) {
        return invoke(() -> service.doOrderStatus(setup));
    }

    @PostMapping("/delivery")
    public boolean delivery(@RequestBody Setup setup) {
        return invoke(() -> service.doDelivery(setup));
    }

    @PostMapping("/stock-level")
    public boolean stockLevel(@RequestBody Setup setup) {
        return invoke(() -> service.doStockLevel(setup));
    }

    /*
    APIs for running branches as local transactions, could be called from a @GlobalTransactional method to form a
    XA-based multi-DB transactions.
     */

    @PostMapping("/new-order-txn")
    public boolean newOrderTxn(@RequestBody Setup setup) {
        return invoke(() -> service.doNewOrderTxn(setup, null));
    }

    @PostMapping("/new-order-remote-txn")
    public Optional<List<OrderLine>> newOrderRemoteTxn(@RequestBody NewOrder.PartitionWork work) throws Exception {
        return invoke(() -> service.doNewOrderRemoteTxn(work, null));
    }

    @PostMapping("/payment-txn")
    public boolean paymentTxn(@RequestBody Setup setup) {
        return invoke(() -> service.doPaymentTxn(setup, null));
    }

    @PostMapping("/payment-remote-txn")
    public Optional<CustomerFinder.Customer> paymentRemoteTxn(@RequestBody Payment.RemoteWork work) throws Exception {
        return invoke(() -> service.doPaymentRemoteTxn(work, null));
    }

    @PostMapping("/order-status-txn")
    public boolean orderStatusTxn(@RequestBody Setup setup) {
        return invoke(() -> service.doOrderStatusTxn(setup));
    }

    @PostMapping("/delivery-txn")
    public boolean deliveryTxn(@RequestBody Setup setup) {
        return invoke(() -> service.doDeliveryTxn(setup));
    }

    @PostMapping("/stock-level-txn")
    public boolean stockLevelTxn(@RequestBody Setup setup) {
        return invoke(() -> service.doStockLevelTxn(setup));
    }

    /*
    APIs for Ticket methods, defined only for new-order and payment, since only multi-DB transactions need to include
    ticket operations.
     */

    @PostMapping("/new-order-ticket")
    public boolean newOrderTicket(@RequestBody TpccBranchService.WithTicket<Setup> dist) {
        return invoke(() -> service.doNewOrderTxn(dist.wrapped(), dist.ticket()));
    }

    @PostMapping("/new-order-remote-ticket")
    public Optional<List<OrderLine>> newOrderRemoteTicket(
            @RequestBody TpccBranchService.WithTicket<NewOrder.PartitionWork> workWithTicket) throws Exception {
        return invoke(() -> service.doNewOrderRemoteTxn(workWithTicket.wrapped(), workWithTicket.ticket()));
    }

    @PostMapping("/payment-ticket")
    public boolean paymentTicket(@RequestBody TpccBranchService.WithTicket<Setup> dist) {
        return invoke(() -> service.doPaymentTxn(dist.wrapped(), dist.ticket()));
    }

    @PostMapping("/payment-remote-ticket")
    public Optional<CustomerFinder.Customer> paymentRemoteTicket(
            @RequestBody TpccBranchService.WithTicket<Payment.RemoteWork> work) throws Exception {
        return invoke(() -> service.doPaymentRemoteTxn(work.wrapped(), work.ticket()));
    }

    @RestController
    @RequestMapping("/tpcc/mysql")
    public static class TpccMysqlController extends TpccBranchController {
        public TpccMysqlController(TpccMysqlService ordinary) {
            super(ordinary);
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
