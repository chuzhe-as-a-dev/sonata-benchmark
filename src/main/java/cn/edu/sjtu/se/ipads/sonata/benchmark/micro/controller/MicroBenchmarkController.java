package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.RunResult;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroBenchmarkService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;


@RestController
@RequestMapping("/micro")
public class MicroBenchmarkController {

    private final MicroBenchmarkService microBenchmarkService;

    public MicroBenchmarkController(MicroBenchmarkService microBenchmarkService) {
        this.microBenchmarkService = microBenchmarkService;
    }

    /**
     * The entry point for MySQL-only microbenchmark.
     */
    @PostMapping("/run")
    public ResponseEntity<RunResult> run(@RequestParam("warmUp") Duration warmUp,
                                         @RequestParam("measure") Duration measure,
                                         @RequestParam("coolDown") Duration coolDown, int concurrency, int pgPercentage,
                                         Mode mode, int tableSize, int branchesPerTxn, int readsPerBranch,
                                         int writesPerBranch) {
        try {
            microBenchmarkService.init(warmUp, measure, coolDown, concurrency, pgPercentage, mode, tableSize,
                    branchesPerTxn, readsPerBranch, writesPerBranch);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new RunResult(e.getMessage(), 0, null));
        }

        var result = microBenchmarkService.run();
        if (result.warning() != null) {
            return ResponseEntity.internalServerError().body(result);
        }

        return ResponseEntity.ok(result);
    }
}
