package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controllers;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.RunResult;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.MicroRootController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TxnType;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

@RestController
@RequestMapping("/tpcc")
public class TpccClientController {
    public record Mix(int newOrder, int payment, int orderStatus, int delivery, int stockLevel) {
        public boolean valid() {
            return this.newOrder + this.payment + this.orderStatus + this.delivery + this.stockLevel == 100;
        }
    }

    public record WorkRequest(Distribution distribution, TxnType type) {
    }

    private final Logger logger = LoggerFactory.getLogger(TpccClientController.class);

    private final RestClient aggregateClient;


    public TpccClientController(RestClient.Builder builder, SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                                BenchmarkProperties benchmarkProperties, ServerProperties serverProperties) {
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
                                         @RequestParam(defaultValue = "true") boolean clearHistories,
                                         @RequestParam(defaultValue = "45") int newOrderPercentage,
                                         @RequestParam(defaultValue = "43") int paymentPercentage,
                                         @RequestParam(defaultValue = "4") int orderStatusPercentage,
                                         @RequestParam(defaultValue = "4") int deliveryPercentage,
                                         @RequestParam(defaultValue = "4") int stockLevelPercentage) {
        if (pgPercentage < 0 || pgPercentage > 100) {
            return ResponseEntity.badRequest()
                    .body(new RunResult("bad request",
                            "pgPercentage (currently %d) should be within [0, 100].".formatted(pgPercentage), 0, null));
        }

        if (remoteItemChance < 0 || remoteItemChance > 100) {
            return ResponseEntity.badRequest()
                    .body(new RunResult("bad request",
                            "remoteItemChance (currently %d) should be within [0, 100].".formatted(remoteItemChance), 0,
                            null));
        }

        Mix mix = new Mix(newOrderPercentage, paymentPercentage, orderStatusPercentage, deliveryPercentage,
                stockLevelPercentage);
        if (!mix.valid()) {
            return ResponseEntity.badRequest()
                    .body(new RunResult("bad request", "transaction type does not add up to 100.", 0, null));
        }

        MultiValueMap<String, String> initParams = new LinkedMultiValueMap<>();
        initParams.add("warehouses", String.valueOf(warehouses));
        initParams.add("clearHistories", String.valueOf(clearHistories));
        aggregateClient.post().uri("/tpcc/init").body(initParams).retrieve().toBodilessEntity();

        List<Distribution> distributions = new ArrayList<>();
        if (concurrency < warehouses) {
            // Only first <concurrency> warehouses are assigned, since TPC-C requires terminals binding to fixed
            // warehouses. Note that, other warehouses might still be accessed due to remote items or remote orders.
            for (int warehouseId = 1; warehouseId <= concurrency; warehouseId++) {
                Distribution distribution = new Distribution(warehouseId, warehouses, 1, Constants.DIST_PER_WH,
                        pgPercentage, remoteItemChance);
                distributions.add(distribution);
            }
        } else {
            if (concurrency % warehouses != 0) {
                logger.warn("Warehouses (currently {}) are not evenly assigned to workers (currently {})!", warehouses,
                        concurrency);
            }

            // Copied from BenchBase:
            // We distribute terminals evenly across the warehouses. E.g. if there are 10 terminals across 7 warehouses,
            // they are distributed as 1, 1, 2, 1, 2, 1, 2
            final double terminalsPerWarehouse = (double) concurrency / warehouses;
            for (int w = 0; w < warehouses; w++) {
                // Compute the number of terminals in *this* warehouse
                int lowerTerminalIndex = (int) (w * terminalsPerWarehouse);
                int upperTerminalIndex = (int) ((w + 1) * terminalsPerWarehouse);
                // protect against double rounding errors
                int warehouseId = w + 1;
                if (warehouseId == warehouses) {
                    upperTerminalIndex = concurrency;
                }
                int numTerminals = upperTerminalIndex - lowerTerminalIndex;

                if (numTerminals > Constants.DIST_PER_WH) {
                    return ResponseEntity.badRequest()
                            .body(new RunResult("bad request",
                                    "Too many workers to assign unique districts for stock level transaction.", 0,
                                    null));
                }

                int districtsPerTerminal = Constants.DIST_PER_WH / numTerminals;
                for (int i = 0; i < numTerminals; i++) {
                    // Note that indexes start with 0, so we add 1 to (only) begin index to get an inclusive ID range.
                    int districtIndexBegin = i * districtsPerTerminal;
                    int districtIndexEnd = districtIndexBegin + districtsPerTerminal;
                    if (i == numTerminals - 1) {
                        districtIndexEnd = Constants.DIST_PER_WH;
                    }

                    Distribution distribution = new Distribution(warehouseId, warehouses, districtIndexBegin + 1,
                            districtIndexEnd, pgPercentage, remoteItemChance);
                    distributions.add(distribution);
                }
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

                    TxnType nextTxn = pickOne(mix);
                    long nowInMs = System.currentTimeMillis();
                    while (nowInMs < endTimeInMs && !stop.get()) {
                        long t0 = System.nanoTime();
                        boolean ok;

                        try {
                            switch (mode) {
                                case NO_TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                        .uri("/tpcc/unit-of-work")
                                        .body(new WorkRequest(distribution, nextTxn))
                                        .retrieve()
                                        .body(Boolean.class));
                                case TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                        .uri("/tpcc/unit-of-work-txn")
                                        .body(new WorkRequest(distribution, nextTxn))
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

                        // Retry until success
                        if (ok) {
                            nextTxn = pickOne(mix);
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

    private TxnType pickOne(Mix mix) {
        int dice = ThreadLocalRandom.current().nextInt(100);
        if (dice < mix.newOrder()) {
            return TxnType.NO;
        }
        dice -= mix.newOrder();

        if (dice < mix.payment()) {
            return TxnType.PAY;
        }
        dice -= mix.payment();

        if (dice < mix.orderStatus()) {
            return TxnType.OS;
        }
        dice -= mix.orderStatus();

        if (dice < mix.delivery()) {
            return TxnType.DEL;
        }

        return TxnType.SL;
    }
}
