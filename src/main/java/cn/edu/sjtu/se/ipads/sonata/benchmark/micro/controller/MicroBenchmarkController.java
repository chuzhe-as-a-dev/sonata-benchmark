package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.RunResult;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroControlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroWorkloadService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;


@RestController
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.LOAD_GENERATOR)
@RequestMapping("/micro")
public class MicroBenchmarkController {

    private final MicroWorkloadService workloadService;
    private final MicroControlService controlService;

    public MicroBenchmarkController(MicroWorkloadService workloadService, MicroControlService controlService) {
        this.workloadService = workloadService;
        this.controlService = controlService;
    }

    @PostMapping("/run")
    public ResponseEntity<RunResult> run(@RequestParam("warmUp") Duration warmUp,
            @RequestParam("measure") Duration measure,
            @RequestParam(value = "interval", defaultValue = "PT10S") Duration interval, Integer concurrency,
            Integer offeredLoad, int pgPercentage, Mode mode, int tableSize,
            int branchesPerTxn, int readsPerBranch, int writesPerBranch, double skewness) {
        try {
            validateRunParameters(concurrency, offeredLoad, tableSize, branchesPerTxn, readsPerBranch,
                    writesPerBranch, skewness);
            workloadService.init(warmUp, measure, interval, pgPercentage, mode, tableSize,
                    branchesPerTxn, readsPerBranch, writesPerBranch, skewness);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new RunResult(e.getMessage(), 0, null, null));
        }

        var result = workloadService.run(concurrency, offeredLoad);
        if (result.warning() != null) {
            return ResponseEntity.internalServerError().body(result);
        }

        return ResponseEntity.ok(result);
    }

    private static void validateRunParameters(Integer concurrency, Integer offeredLoad, int tableSize,
            int branchesPerTxn, int readsPerBranch, int writesPerBranch, double skewness) {
        if ((concurrency == null) == (offeredLoad == null)) {
            throw new IllegalArgumentException("exactly one of concurrency and offeredLoad must be given");
        }
        if (concurrency != null && concurrency <= 0) {
            throw new IllegalArgumentException("concurrency must be greater than 0");
        }
        if (offeredLoad != null && offeredLoad <= 0) {
            throw new IllegalArgumentException("offeredLoad must be greater than 0");
        }
        if (tableSize <= 0) {
            throw new IllegalArgumentException("tableSize must be greater than 0");
        }
        if (branchesPerTxn <= 0) {
            throw new IllegalArgumentException("branchesPerTxn must be greater than 0");
        }
        if (readsPerBranch < 0) {
            throw new IllegalArgumentException("readsPerBranch must not be negative");
        }
        if (writesPerBranch < 0) {
            throw new IllegalArgumentException("writesPerBranch must not be negative");
        }
        if (!Double.isFinite(skewness) || skewness < 0.5 || skewness >= 1.0) {
            throw new IllegalArgumentException(
                    "skewness must be between 0.5 (inclusive) and 1.0 (exclusive) but was " + skewness);
        }

        int hotRangeSize = (int) (tableSize * (1 - skewness));
        long hotKeysPerBranch = (long) Math.ceil(readsPerBranch * skewness)
                                + (long) Math.ceil(writesPerBranch * skewness);
        long coldKeysPerBranch = (long) readsPerBranch + writesPerBranch - hotKeysPerBranch;
        if (hotKeysPerBranch * branchesPerTxn > hotRangeSize) {
            throw new IllegalArgumentException("requested hot keys exceed the skewed access range");
        }
        if (coldKeysPerBranch * branchesPerTxn > tableSize - hotRangeSize) {
            throw new IllegalArgumentException("requested cold keys exceed the non-skewed access range");
        }
    }

    @PostMapping("/init")
    public void init(int tables, int tableSize, boolean drop, Mode mode) throws Exception {
        controlService.init(tables, tableSize, drop, mode);
    }

    @PostMapping("/restore")
    public void restore(int tables, int tableSize, Mode mode) throws Exception {
        requireScalarControlMode(mode, "restore");
        controlService.restore(tables, tableSize, mode);
    }

    @PostMapping("/dump")
    public void dump(int tables, int tableSize, Mode mode) throws Exception {
        requireScalarControlMode(mode, "dump");
        controlService.dump(tables, tableSize, mode);
    }

    @PostMapping("/reset-and-dump-if-not-restorable")
    public void resetAndDumpIfNotRestorable(int tables, int tableSize, Mode mode) throws Exception {
        requireScalarControlMode(mode, "reset-and-dump-if-not-restorable");
        controlService.resetAndDumpIfNotRestorable(tables, tableSize, mode);
    }

    private static void requireScalarControlMode(Mode mode, String action) {
        if (mode != Mode.SCALAR) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Micro %s is only implemented for SCALAR".formatted(action));
        }
    }
}
