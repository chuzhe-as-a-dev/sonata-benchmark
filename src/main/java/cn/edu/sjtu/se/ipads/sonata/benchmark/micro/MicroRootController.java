package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.RunResult;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.core.exception.TmTransactionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.lang.reflect.UndeclaredThrowableException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;


@RestController
@RequestMapping("/micro")
public class MicroRootController {
    private final Logger logger = LoggerFactory.getLogger(MicroRootController.class);

    private final RestClient aggregateClient;
    private final MicroWorkService workService;

    public enum Mode {NO_TXN, TXN}

    public MicroRootController(RestClient.Builder builder,
                               SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                               BenchmarkProperties benchmarkProperties,
                               MicroWorkService workService,
                               ServerProperties serverProperties) {
        this.workService = workService;

        // Used when being requested as business logic provider
        this.aggregateClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + benchmarkProperties.getAggregateServiceHost() + ":" + serverProperties.getPort())
                .build();
    }

    /**
     * The entry point for MySQL-only microbenchmark.
     */
    @PostMapping("/benchmark")
    public ResponseEntity<RunResult> run(@RequestParam(defaultValue = "100") int tableSize,
                                         @RequestParam(defaultValue = "PT0S") Duration warmUp,
                                         @RequestParam(defaultValue = "PT1S") Duration duration,
                                         @RequestParam(defaultValue = "PT0S") Duration coolDown,
                                         @RequestParam(defaultValue = "16") int concurrency,
                                         @RequestParam(defaultValue = "50") int pgPercentage,
                                         @RequestParam(defaultValue = "1") int branchesPerTxn,
                                         @RequestParam(defaultValue = "1") int readsPerBranch,
                                         @RequestParam(defaultValue = "1") int writesPerBranch,
                                         @RequestParam(defaultValue = "NO_TXN") Mode mode) {
        if (pgPercentage < 0 || pgPercentage > 100) {
            return ResponseEntity.badRequest()
                    .body(new RunResult("bad request", "pgPercentage should be within [0, 100].", 0, null));
        }

        if ((readsPerBranch + writesPerBranch) * branchesPerTxn > tableSize) {
            return ResponseEntity.badRequest()
                    .body(new RunResult("bad request", "Table too small to avoid intra-txn conflicts.", 0, null));
        }

        workService.init(branchesPerTxn, tableSize);
        workService.prepareDummyTable();

        Collection<Long> successLatenciesInNs = new ConcurrentLinkedQueue<>();
        Collection<Long> failureLatenciesInNs = new ConcurrentLinkedQueue<>();

        long startTimeInMs = System.currentTimeMillis();
        long endTimeInMs = startTimeInMs + warmUp.plus(duration).plus(coolDown).toMillis();

        AtomicBoolean stop = new AtomicBoolean(false);
        ConcurrentLinkedQueue<String> stopReasons = new ConcurrentLinkedQueue<>();

        Runnable worker = () -> {
            long warmUpInMs = warmUp.toMillis();
            long warmUpAndMeasureInMs = warmUp.plus(duration).toMillis();

            long nowInMs = System.currentTimeMillis();
            while (nowInMs < endTimeInMs && !stop.get()) {
                MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
                params.add("pgPercentage", pgPercentage);
                params.add("branches", branchesPerTxn);
                params.add("readsPerBranch", readsPerBranch);
                params.add("writesPerBranch", writesPerBranch);
                params.add("tableSize", tableSize);

                long t0 = System.nanoTime();
                boolean ok;

                try {
                    switch (mode) {
                        case NO_TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                .uri("/micro/unit-of-work")
                                .body(params)
                                .retrieve()
                                .body(Boolean.class));
                        case TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                .uri("/micro/unit-of-work-txn")
                                .body(params)
                                .retrieve()
                                .body(Boolean.class));
                        default -> throw new IllegalStateException("Unexpected value: " + mode);
                    }
                } catch (Exception e) {
                    logger.error("Worker stopped due to error: {}", e.getMessage());
                    stop.set(true);
                    stopReasons.add(e.toString());
                    break;
                }

                // Record only if *started* in measuring period.
                long latency = System.nanoTime() - t0;
                if (nowInMs - startTimeInMs > warmUpInMs & nowInMs - startTimeInMs < warmUpAndMeasureInMs) {
                    if (ok) {
                        successLatenciesInNs.add(latency);
                    } else {
                        failureLatenciesInNs.add(latency);
                    }
                }

                nowInMs = System.currentTimeMillis();
            }
        };

        StringBuilder metaSummary;
        double totalRunTimeInSec;
        try (ExecutorService threadPool = Executors.newFixedThreadPool(concurrency)) {
            for (int i = 0; i < concurrency; i++) {
                threadPool.submit(worker);
            }
        } finally {
            totalRunTimeInSec = (System.currentTimeMillis() - startTimeInMs) / 1000.0;
            metaSummary = new StringBuilder(String.format(
                    "[Micro] All queries finished in %.01fs (including %.01fs/%.01fs warm-up/cool-down)\n",
                    totalRunTimeInSec,
                    warmUp.toMillis() / 1000.0,
                    coolDown.toMillis() / 1000.0));
            metaSummary.append(String.format("[Micro] Measure Duration: %.01fs, Concurrency: %d, Mode: %s ========\n",
                    duration.toMillis() / 1000.0,
                    concurrency,
                    mode));
        }

        List<Long> aggregateInNs = Stream.concat(successLatenciesInNs.stream(), failureLatenciesInNs.stream())
                .sorted()
                .toList();
        Map<String, RunResult.Entry> entries = new HashMap<>();
        entries.put("success", RunResult.Entry.make(successLatenciesInNs, duration, "Success"));
        entries.put("failure", RunResult.Entry.make(failureLatenciesInNs, duration, "Failure"));
        entries.put("overall", RunResult.Entry.make(aggregateInNs, duration, "Overall"));

        if (stop.get()) {
            StringBuilder warning = new StringBuilder(
                    "WARNING: some worker threads have encountered unexpected errors:\n");
            var reason = stopReasons.poll();
            while (reason != null) {
                warning.append(reason);
                warning.append("\n");
                reason = stopReasons.poll();
            }

            return ResponseEntity.internalServerError()
                    .body(new RunResult(metaSummary.toString(), warning.toString(), totalRunTimeInSec, entries));
        }

        return ResponseEntity.ok(new RunResult(metaSummary.toString(), null, totalRunTimeInSec, entries));
    }

    @PostMapping("/unit-of-work-txn")
    public boolean workUnitTxn(int pgPercentage,
                               int branches,
                               int readsPerBranch,
                               int writesPerBranch,
                               int tableSize) throws Throwable {
        try {
            workService.doWorkTxn(pgPercentage, branches, readsPerBranch, writesPerBranch, tableSize);
        } catch (GlobalTransactionAbort e) {
            return false;
        } catch (UndeclaredThrowableException e) {
            Throwable cause = e.getCause();
            if (cause instanceof TmTransactionException & cause.getMessage().contains("transaction timeout")) {
                // Likely timeout caused by inter-branch deadlock
                return false;
            }
            throw cause;
        }
        return true;
    }

    @PostMapping("/unit-of-work")
    public boolean workUnit(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, int tableSize) {
        return workService.doWork(pgPercentage, branches, readsPerBranch, writesPerBranch, tableSize);
    }
}
