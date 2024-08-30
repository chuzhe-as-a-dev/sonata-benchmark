package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc")
public class TpccBranchController {
    private final TpccMysqlService mysqlService;
    private final TpccPgService pgService;

    public TpccBranchController(TpccMysqlService mysqlService, TpccPgService pgService) {
        this.mysqlService = mysqlService;
        this.pgService = pgService;
    }

    @PostMapping("/init/mysql")
    public void mysqlInit(@RequestBody int warehouses) {
        mysqlService.init(warehouses);
    }

    @PostMapping("/init/pg")
    public void pgInit(@RequestBody int warehouses) {
        pgService.init(warehouses);
    }

    @PostMapping("/new-order/mysql")
    public void mysqlNewOrder(@RequestBody Distribution distribution) {
        mysqlService.doNewOrder(distribution);
    }

    @PostMapping("/new-order/pg")
    public void pgNewOrder(@RequestBody Distribution distribution) {
    }

    @PostMapping("/payment/mysql")
    public void mysqlPayment(@RequestBody Distribution distribution) {
        mysqlService.doNewOrder(distribution);
    }

    @PostMapping("/payment/pg")
    public void pgPayment(@RequestBody Distribution distribution) {
    }

    @PostMapping("/order-status/mysql")
    public void mysqlOrderStatus(@RequestBody Distribution distribution) {
        mysqlService.doNewOrder(distribution);
    }

    @PostMapping("/order-status/pg")
    public void pgOrderStatus(@RequestBody Distribution distribution) {
    }

    @PostMapping("/delivery/mysql")
    public void mysqlDelivery(@RequestBody Distribution distribution) {
        mysqlService.doNewOrder(distribution);
    }

    @PostMapping("/delivery/pg")
    public void pgDelivery(@RequestBody Distribution distribution) {
    }

    @PostMapping("/stock-level/mysql")
    public void mysqlStockLevel(@RequestBody Distribution distribution) {
        mysqlService.doNewOrder(distribution);
    }

    @PostMapping("/stock-level/pg")
    public void pgStockLevel(@RequestBody Distribution distribution) {
    }
}
