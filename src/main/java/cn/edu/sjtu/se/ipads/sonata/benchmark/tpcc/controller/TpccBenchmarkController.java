package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.RunResult;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccWorkloadService;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/tpcc")
@ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.LOAD_GENERATOR)
public class TpccBenchmarkController {

    private final TpccWorkloadService workloadService;


    public TpccBenchmarkController(TpccWorkloadService workloadService) {
        this.workloadService = workloadService;
    }

    @PostMapping("/run")
    public ResponseEntity<RunResult> run(@RequestParam("warmUp") Duration warmUp,
            @RequestParam("measure") Duration measure,
            @RequestParam(value = "interval", defaultValue = "PT10S") Duration interval,
            int terminals, Integer offeredLoad, int pgPercentage, Mode mode,
            int warehouses, int partitions, int remoteItemChance, int newOrderPercentage,
            int paymentPercentage, int orderStatusPercentage, int deliveryPercentage, int stockLevelPercentage) {
        try {
            validateRunParameters(terminals, offeredLoad);
            workloadService.init(warmUp, measure, interval, terminals, pgPercentage, mode, warehouses,
                    partitions, remoteItemChance, newOrderPercentage, paymentPercentage,
                    orderStatusPercentage, deliveryPercentage, stockLevelPercentage);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new RunResult(e.getMessage(), 0, null, null));
        }

        var result = offeredLoad == null
                ? workloadService.run(terminals, null)
                : workloadService.run(null, offeredLoad);
        if (result.warning() != null) {
            return ResponseEntity.internalServerError().body(result);
        }

        return ResponseEntity.ok(result);
    }

    private static void validateRunParameters(int terminals, Integer offeredLoad) {
        if (terminals <= 0) {
            throw new IllegalArgumentException("terminals must be greater than 0");
        }
        if (offeredLoad != null && offeredLoad <= 0) {
            throw new IllegalArgumentException("offeredLoad must be greater than 0");
        }
    }
}
