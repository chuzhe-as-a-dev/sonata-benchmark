package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.MindfulController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccBranchService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.CustomerFinder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Payment;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

public class TpccBranchController extends MindfulController {
    private final TpccBranchService ordinary;
    private final TpccBranchService epoxy;

    public TpccBranchController(TpccBranchService ordinary, TpccBranchService epoxy) {
        this.ordinary = ordinary;
        this.epoxy = epoxy;
    }

    @PostMapping("/init")
    public void init(int warehouses, boolean clearHistories) {
        ordinary.init(warehouses, clearHistories);
        epoxy.init(warehouses, clearHistories);
    }

    @PostMapping("/new-order")
    public boolean newOrder(@RequestBody Distribution dist) {
        return invoke(() -> ordinary.doNewOrder(dist, null));
    }

    @PostMapping("/new-order-remote")
    public List<OrderLine> newOrderRemote(@RequestBody NewOrder.RemoteWork work) {
        return invoke(() -> ordinary.doNewOrderRemote(work, null));
    }

    @PostMapping("/new-order-ticket")
    public boolean newOrderTicket(@RequestBody TpccBranchService.WithTicket<Distribution> dist) {
        return invoke(() -> ordinary.doNewOrder(dist.wrapped(), dist.ticket()));
    }

    @PostMapping("/new-order-remote-ticket")
    public List<OrderLine> newOrderRemoteTicket(@RequestBody TpccBranchService.WithTicket<NewOrder.RemoteWork> work) {
        return invoke(() -> ordinary.doNewOrderRemote(work.wrapped(), work.ticket()));
    }

    @PostMapping("/payment")
    public boolean payment(@RequestBody Distribution dist) {
        return invoke(() -> ordinary.doPayment(dist, null));
    }

    @PostMapping("/payment-remote")
    public CustomerFinder.Customer paymentRemote(@RequestBody Payment.RemoteWork work) {
        return invoke(() -> ordinary.doPaymentRemote(work, null));
    }

    @PostMapping("/payment-ticket")
    public boolean paymentTicket(@RequestBody TpccBranchService.WithTicket<Distribution> dist) {
        return invoke(() -> ordinary.doPayment(dist.wrapped(), dist.ticket()));
    }

    @PostMapping("/payment-remote-ticket")
    public CustomerFinder.Customer paymentRemoteTicket(
            @RequestBody TpccBranchService.WithTicket<Payment.RemoteWork> work) {
        return invoke(() -> ordinary.doPaymentRemote(work.wrapped(), work.ticket()));
    }

    @PostMapping("/order-status")
    public boolean orderStatus(@RequestBody Distribution dist) {
        return invoke(() -> ordinary.doOrderStatus(dist));
    }

    @PostMapping("/delivery")
    public boolean delivery(@RequestBody Distribution dist) {
        return invoke(() -> ordinary.doDelivery(dist));
    }

    @PostMapping("/stock-level")
    public boolean stockLevel(@RequestBody Distribution dist) {
        return invoke(() -> ordinary.doStockLevel(dist));
    }
}
