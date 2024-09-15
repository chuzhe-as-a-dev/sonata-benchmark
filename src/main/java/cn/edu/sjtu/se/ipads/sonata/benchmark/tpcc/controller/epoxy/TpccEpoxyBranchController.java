package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.epoxy.TpccEpoxyBranchService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy.EpoxyNewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy.EpoxyPayment;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.BranchResult;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithTxnContext;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

public class TpccEpoxyBranchController {
    protected final TpccEpoxyBranchService service;

    public TpccEpoxyBranchController(TpccEpoxyBranchService service) {
        this.service = service;
    }

    @PostMapping("/init")
    public void init(int warehouses, boolean clearHistories,
            @RequestParam(name = "clearTables", defaultValue = "false") boolean clearTables) {
        service.init(warehouses, clearHistories, clearTables);
    }

    @PostMapping("/new-order-prologue")
    public WithBranchResult<Integer> newOrderPrologue(
            @RequestBody WithTxnContext<EpoxyNewOrder.Context> req) throws Exception {
        return service.newOrderPrologue(req);
    }

    @PostMapping("/new-order-remote")
    public WithBranchResult<List<OrderLine>> newOrderRemote(
            @RequestBody WithTxnContext<cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder.RemoteWork> req) throws Exception {
        return service.newOrderRemote(req);
    }

    @PostMapping("/new-order-epilogue")
    public BranchResult newOrderEpilogue(@RequestBody WithTxnContext<TpccEpoxyBranchService.NewOrderEndRequest> req) {
        return service.newOrderEpilogue(req);
    }

    @PostMapping("/payment-prologue")
    public WithBranchResult<EpoxyPayment.Context> paymentPrologue(
            @RequestBody WithTxnContext<EpoxyPayment.Context> req) throws Exception {
        return service.paymentPrologue(req);
    }

    @PostMapping("/payment-remote")
    public WithBranchResult<EpoxyPayment.Context> paymentRemote(
            @RequestBody WithTxnContext<EpoxyPayment.Context> req) throws Exception {
        return service.paymentRemote(req);
    }

    @PostMapping("/payment-epilogue")
    public BranchResult paymentEpilogue(@RequestBody WithTxnContext<EpoxyPayment.Context> req) {
        return service.paymentEpilogue(req);
    }

}
