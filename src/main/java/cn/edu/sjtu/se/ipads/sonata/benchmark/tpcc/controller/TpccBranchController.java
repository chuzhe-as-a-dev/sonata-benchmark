package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.MindfulController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccBranchService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.CustomerFinder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Payment;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.Optional;

public class TpccBranchController extends MindfulController {
    private final TpccBranchService service;

    public TpccBranchController(TpccBranchService service) {
        this.service = service;
    }

    @PostMapping("/init")
    public void init(int warehouses, boolean clearHistories) throws Exception {
        service.init(warehouses, clearHistories);
    }

    @PostMapping("/drop-tables")
    public void dropTables(int warehouses) {
        service.dropTables(warehouses);
    }

    @PostMapping("/new-order")
    public boolean newOrder(@RequestBody Setup setup) {
        return invoke(() -> service.doNewOrder(setup, null));
    }

    @PostMapping("/new-order-remote")
    public Optional<List<OrderLine>> newOrderRemote(@RequestBody NewOrder.PartitionWork work) throws Exception {
        return invoke(() -> service.doNewOrderRemote(work, null));
    }

    @PostMapping("/new-order-ticket")
    public boolean newOrderTicket(@RequestBody TpccBranchService.WithTicket<Setup> dist) {
        return invoke(() -> service.doNewOrder(dist.wrapped(), dist.ticket()));
    }

    @PostMapping("/new-order-remote-ticket")
    public Optional<List<OrderLine>> newOrderRemoteTicket(
            @RequestBody TpccBranchService.WithTicket<NewOrder.PartitionWork> workWithTicket) throws Exception {
        return invoke(() -> service.doNewOrderRemote(workWithTicket.wrapped(), workWithTicket.ticket()));
    }

    @PostMapping("/payment")
    public boolean payment(@RequestBody Setup setup) {
        return invoke(() -> service.doPayment(setup, null));
    }

    @PostMapping("/payment-remote")
    public Optional<CustomerFinder.Customer> paymentRemote(@RequestBody Payment.RemoteWork work) throws Exception {
        return invoke(() -> service.doPaymentRemote(work, null));
    }

    @PostMapping("/payment-ticket")
    public boolean paymentTicket(@RequestBody TpccBranchService.WithTicket<Setup> dist) {
        return invoke(() -> service.doPayment(dist.wrapped(), dist.ticket()));
    }

    @PostMapping("/payment-remote-ticket")
    public Optional<CustomerFinder.Customer> paymentRemoteTicket(
            @RequestBody TpccBranchService.WithTicket<Payment.RemoteWork> work) throws Exception {
        return invoke(() -> service.doPaymentRemote(work.wrapped(), work.ticket()));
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
}
