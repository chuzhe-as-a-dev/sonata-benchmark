package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.RunResult;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccBenchmarkService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Optional;

@RestController
@RequestMapping("/tpcc")
public class TpccBenchmarkController {

    private final TpccBenchmarkService tpccBenchmarkService;


    public TpccBenchmarkController(TpccBenchmarkService tpccBenchmarkService) {
        this.tpccBenchmarkService = tpccBenchmarkService;
    }

    @PostMapping("/run")
    public ResponseEntity<RunResult> run(@RequestParam("warmUp") Duration warmUp,
            @RequestParam("measure") Duration measure, @RequestParam("coolDown") Duration coolDown, int concurrency,
            int pgPercentage, Mode mode, int warehouses, int partitions, int remoteItemChance, boolean clearHistories,
            int newOrderPercentage, int paymentPercentage, int orderStatusPercentage, int deliveryPercentage,
            int stockLevelPercentage, Optional<Integer> restoreDumpWarehouseNum) {
        try {
            tpccBenchmarkService.init(warmUp, measure, coolDown, concurrency, pgPercentage, mode, warehouses,
                    partitions, remoteItemChance, clearHistories, newOrderPercentage, paymentPercentage,
                    orderStatusPercentage, deliveryPercentage, stockLevelPercentage, restoreDumpWarehouseNum);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new RunResult(e.getMessage(), 0, null));
        }

        var result = tpccBenchmarkService.run();
        if (result.warning() != null) {
            return ResponseEntity.internalServerError().body(result);
        }

        return ResponseEntity.ok(result);
    }
}