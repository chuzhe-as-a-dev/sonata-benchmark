package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controllers;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.RunResult;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.MicroRootController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.services.TpccRootService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Mix;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.core.exception.TmTransactionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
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
@RequestMapping("/tpcc")
public class TpccRootController {
    public record WorkRequest(Distribution distribution, Mix mix) {
    }

    private final Logger logger = LoggerFactory.getLogger(TpccRootController.class);

    private final RestClient aggregateClient;
    private final TpccRootService workService;


    public TpccRootController(RestClient.Builder builder, SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                              BenchmarkProperties benchmarkProperties, TpccRootService workService,
                              ServerProperties serverProperties) {
        this.workService = workService;

        this.aggregateClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + benchmarkProperties.getAggregateServiceHost() + ":" + serverProperties.getPort())
                .build();
    }

    @PostMapping("/run")
    public ResponseEntity<RunResult> run(@RequestParam(defaultValue = "10") int warehouses,
                                         @RequestParam(defaultValue = "1") int remoteItemChance,
                                         @RequestParam(defaultValue = "PT0S") Duration warmUp,
                                         @RequestParam(defaultValue = "PT1S") Duration duration,
                                         @RequestParam(defaultValue = "PT0S") Duration coolDown,
                                         @RequestParam(defaultValue = "4") int concurrency,
                                         @RequestParam(defaultValue = "50") int pgPercentage,
                                         @RequestParam(defaultValue = "NO_TXN") MicroRootController.Mode mode,
                                         @RequestParam(defaultValue = "true") boolean clearHistories) {
        if (pgPercentage < 0 || pgPercentage > 100) {
            return ResponseEntity.badRequest()
                    .body(new RunResult("bad request", "pgPercentage should be within [0, 100].", 0, null));
        }

        if (remoteItemChance < 0 || remoteItemChance > 100) {
            return ResponseEntity.badRequest()
                    .body(new RunResult("bad request", "remoteItemChance should be within [0, 100].", 0, null));
        }

        workService.init(warehouses, clearHistories);
        workService.prepareDummyTable();

        Mix mix = Mix.getDefault();
        if (!mix.valid()) {
            return ResponseEntity.badRequest()
                    .body(new RunResult("bad request", "transaction mix does not add up to 100.", 0, null));
        }

        /*
          The work distribution logic from benchbase. Concurrency <-> num of workers <-> num of terminals
         */
        List<Distribution> distributions = new ArrayList<>();

        // We distribute terminals evenly across the warehouses. E.g. if there are 10 terminals across 7 warehouses,
        // they are distributed as 1, 1, 2, 1, 2, 1, 2
        final double terminalsPerWarehouse = (double) concurrency / warehouses;
        for (int w = 0; w < warehouses; w++) {
            // Compute the number of terminals in *this* warehouse
            int lowerTerminalId = (int) (w * terminalsPerWarehouse);
            int upperTerminalId = (int) ((w + 1) * terminalsPerWarehouse);
            // protect against double rounding errors
            int w_id = w + 1;
            if (w_id == warehouses) {
                upperTerminalId = concurrency;
            }
            int numWarehouseTerminals = upperTerminalId - lowerTerminalId;

            final double districtsPerTerminal = Constants.DIST_PER_WH / (double) numWarehouseTerminals;
            for (int terminalId = 0; terminalId < numWarehouseTerminals; terminalId++) {
                int lowerDistrictId = (int) (terminalId * districtsPerTerminal);
                int upperDistrictId = (int) ((terminalId + 1) * districtsPerTerminal);
                if (terminalId + 1 == numWarehouseTerminals) {
                    upperDistrictId = Constants.DIST_PER_WH;
                }
                lowerDistrictId += 1;

                Distribution distribution = new Distribution(w_id, lowerDistrictId, upperDistrictId, warehouses,
                        pgPercentage, remoteItemChance);
                distributions.add(distribution);
            }
        }

        Collection<Long> successLatenciesInNs = new ConcurrentLinkedQueue<>();
        Collection<Long> failureLatenciesInNs = new ConcurrentLinkedQueue<>();

        long startTimeInMs = System.currentTimeMillis();
        long endTimeInMs = startTimeInMs + warmUp.plus(duration).plus(coolDown).toMillis();

        AtomicBoolean stop = new AtomicBoolean(false);
        ConcurrentLinkedQueue<String> stopReasons = new ConcurrentLinkedQueue<>();

        StringBuilder metaSummary;
        double totalRunTimeInSec;
        try (ExecutorService threadPool = Executors.newFixedThreadPool(concurrency)) {
            for (Distribution distribution : distributions) {
                Runnable worker = () -> {
                    long warmUpInMs = warmUp.toMillis();
                    long warmUpAndMeasureInMs = warmUp.plus(duration).toMillis();

                    long nowInMs = System.currentTimeMillis();
                    while (nowInMs < endTimeInMs && !stop.get()) {
                        long t0 = System.nanoTime();
                        boolean ok;

                        try {
                            switch (mode) {
                                case NO_TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                        .uri("/tpcc/unit-of-work")
                                        .body(new WorkRequest(distribution, mix))
                                        .retrieve()
                                        .body(Boolean.class));
                                case TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                        .uri("/tpcc/unit-of-work-txn")
                                        .body(new WorkRequest(distribution, mix))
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

                threadPool.submit(worker);
            }
        } finally {
            totalRunTimeInSec = (System.currentTimeMillis() - startTimeInMs) / 1000.0;
            metaSummary = new StringBuilder(String.format(
                    "[Micro] All queries finished in %.01fs (including %.01fs/%.01fs warm-up/cool-down)\n",
                    totalRunTimeInSec, warmUp.toMillis() / 1000.0, coolDown.toMillis() / 1000.0));
            metaSummary.append(String.format("[Micro] Measure Duration: %.01fs, Concurrency: %d, Mode: %s ========\n",
                    duration.toMillis() / 1000.0, concurrency, mode));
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
    public boolean workUnitTxn(@RequestBody WorkRequest request) throws Throwable {
        try {
            workService.doWorkTxn(request.distribution, request.mix);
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
    public boolean workUnit(@RequestBody WorkRequest request) {
        return workService.doWork(request.distribution, request.mix);
    }
}
