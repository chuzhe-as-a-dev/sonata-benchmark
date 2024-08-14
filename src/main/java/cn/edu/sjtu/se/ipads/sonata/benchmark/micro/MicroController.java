package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import cn.edu.sjtu.se.ipads.sonata.benchmark.RunResult;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.core.exception.TmTransactionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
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
public class MicroController {
    private final Logger logger = LoggerFactory.getLogger(MicroController.class);

    private final RestClient aggregateClient;
    private final RestClient mysqlClient;
    private final RestClient pgClient;
    private final MicroWorkService workService;
    private final MicroMysqlService mysqlService;
    private final MicroPgService pgService;

    public enum Mode {NO_TXN, TXN}

    public MicroController(MicroMysqlService mysqlService,
                           MicroPgService pgService,
                           RestClient.Builder builder,
                           SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                           MicroProperties microProperties, MicroWorkService workService) {
        // Used when being requested as db service provider
        this.workService = workService;
        this.mysqlService = mysqlService;
        this.pgService = pgService;

        // avoid global customization
        RestClient.Builder builderClone = builder.clone().requestInterceptor(seataRestTemplateInterceptor);

        // Used when being requested as business logic provider
        this.aggregateClient = builderClone.baseUrl("http://" + microProperties.getAggregateServiceHost() + ":8080")
                .build();
        this.mysqlClient = builderClone.baseUrl("http://" + microProperties.getMysqlServiceHost() + ":8080")
                .build();
        this.pgClient = builderClone.baseUrl("http://" + microProperties.getPgServiceHost() + ":8080")
                .build();
    }

    /**
     * The entry point for MySQL-only microbenchmark.
     */
    @PostMapping("/benchmark")
    public ResponseEntity<RunResult> runMysql(@RequestParam(defaultValue = "100") int tableSize,
                                              @RequestParam(defaultValue = "2") Duration warmUp,
                                              @RequestParam(defaultValue = "4") Duration duration,
                                              @RequestParam(defaultValue = "2") Duration coolDown,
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

        init(tableSize);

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

    /**
     * Entry point of a MySQL-only global transaction.
     */
    @PostMapping("/unit-of-work-txn")
    public boolean mysqlOnlyTxn(int pgPercentage,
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
    public boolean mysqlOnly(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, int tableSize) {
        return workService.doWork(pgPercentage, branches, readsPerBranch, writesPerBranch, tableSize);
    }

    @PostMapping("/branch/mysql")
    public boolean mysqlBranch(ArrayList<Integer> readSet, ArrayList<Integer> writeSet) {
        try {
            mysqlService.doBranch(readSet, writeSet);
        } catch (PessimisticLockingFailureException e) {
            // Likely intra-branch deadlock
            return false;
        } catch (CannotCreateTransactionException e) {
            // Likely timeout caused by inter-branch deadlock
            return false;
        }
        return true;
    }

    @PostMapping("/branch/pg")
    public boolean pgBranch(ArrayList<Integer> readSet, ArrayList<Integer> writeSet) {
        try {
            pgService.doBranch(readSet, writeSet);
        } catch (PessimisticLockingFailureException e) {
            // Likely intra-branch deadlock
            return false;
        } catch (CannotCreateTransactionException e) {
            // Likely timeout caused by inter-branch deadlock
            return false;
        } catch (TransactionSystemException e) {
            // Likely caused by commit (which is branch prepare indeed) failure
            return false;
        }
        return true;
    }

    private void init(int tableSize) {
        long loadStart = System.currentTimeMillis();

        MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
        params.add("tableSize", tableSize);
        mysqlClient.post().uri("/micro/init/mysql").body(params).retrieve().toBodilessEntity();
        pgClient.post().uri("/micro/init/pg").body(params).retrieve().toBodilessEntity();

        logger.info("Done loading micro benchmark database in {}ms", System.currentTimeMillis() - loadStart);
    }

    @PostMapping("/init/mysql")
    private void mysqlInit(int tableSize) {
        mysqlService.init(tableSize);
    }

    @PostMapping("/init/pg")
    private void pgInit(int tableSize) {
        pgService.init(tableSize);
    }
}
