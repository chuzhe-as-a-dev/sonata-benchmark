package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.core.exception.TmTransactionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.lang.reflect.UndeclaredThrowableException;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.Utils.statistics;

@RestController
@RequestMapping("/micro")
public class MicroController {
    private final Logger logger = LoggerFactory.getLogger(MicroController.class);

    private final RestClient aggregateClient;
    private final MicroMysqlService microMysqlService;
    private final MicroPgService microPgService;

    public enum Mode {NO_TXN, TXN}

    public MicroController(MicroMysqlService microMysqlService,
                           MicroPgService microPgService,
                           RestClient.Builder builder,
                           SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                           MicroProperties microProperties) {
        // Used when being requested as db service provider
        this.microMysqlService = microMysqlService;
        this.microPgService = microPgService;

        // avoid global customization
        RestClient.Builder builderClone = builder.clone().requestInterceptor(seataRestTemplateInterceptor);

        // Used when being requested as business logic provider
        this.aggregateClient = builderClone.baseUrl("http://" + microProperties.getAggregateServiceHost() + ":8080")
                .build();
    }

    /**
     * The entry point for MySQL-only microbenchmark.
     */
    @PostMapping("/benchmark/mysql-only")
    public ResponseEntity<String> runMysql(@RequestParam(defaultValue = "100") int tableSize,
                                           @RequestParam(defaultValue = "2") Duration warmUp,
                                           @RequestParam(defaultValue = "4") Duration duration,
                                           @RequestParam(defaultValue = "2") Duration coolDown,
                                           @RequestParam(defaultValue = "16") int concurrency,
                                           @RequestParam(defaultValue = "1") int branchesPerTxn,
                                           @RequestParam(defaultValue = "1") int readsPerBranch,
                                           @RequestParam(defaultValue = "1") int writesPerBranch,
                                           @RequestParam(defaultValue = "NO_TXN") Mode mode) throws SQLException {
        init(tableSize);

        Collection<Long> successLatenciesInNs = new ConcurrentLinkedQueue<>();
        Collection<Long> failureLatenciesInNs = new ConcurrentLinkedQueue<>();

        long startTimeInMs = System.currentTimeMillis();
        long endTimeInMs = startTimeInMs + warmUp.plus(duration).plus(coolDown).toMillis();

        AtomicBoolean stop = new AtomicBoolean(false);

        Runnable worker = () -> {
            long warmUpInMs = warmUp.toMillis();
            long warmUpAndMeasureInMs = warmUp.plus(duration).toMillis();

            long nowInMs = System.currentTimeMillis();
            while (nowInMs < endTimeInMs && !stop.get()) {
                MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
                params.add("branches", branchesPerTxn);
                params.add("readsPerBranch", readsPerBranch);
                params.add("writesPerBranch", writesPerBranch);
                params.add("tableSize", tableSize);

                long t0 = System.nanoTime();
                boolean ok;

                try {
                    switch (mode) {
                        case NO_TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                .uri("/micro/unit-of-work/mysql-only")
                                .body(params)
                                .retrieve()
                                .body(Boolean.class));
                        case TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                .uri("/micro/unit-of-work/mysql-only-txn")
                                .body(params)
                                .retrieve()
                                .body(Boolean.class));
                        default -> throw new IllegalStateException("Unexpected value: " + mode);
                    }
                } catch (Exception e) {
                    logger.error("Worker stopped due to error: {}", e.getMessage());
                    stop.set(true);
                    break;
                }

                // Record only if started in measuring period.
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

        String summary = "";
        try (ExecutorService threadPool = Executors.newFixedThreadPool(concurrency)) {
            for (int i = 0; i < concurrency; i++) {
                threadPool.submit(worker);
            }
        } finally {
            summary += String.format(
                    "[Micro] All queries finished in %.01fs (including %.01fs/%.01fs warm-up/cool-down)\n",
                    (System.currentTimeMillis() - startTimeInMs) / 1000.0,
                    warmUp.toMillis() / 1000.0,
                    coolDown.toMillis() / 1000.0);
            summary += String.format("[Micro] Measure Duration: %.01fs, Concurrency: %d, Mode: %s ========\n",
                    duration.toMillis() / 1000.0,
                    concurrency,
                    mode);
            List<Long> aggregateInNs = Stream.concat(successLatenciesInNs.stream(), failureLatenciesInNs.stream())
                    .sorted()
                    .toList();
            summary += statistics(successLatenciesInNs, duration, "Success");
            summary += statistics(failureLatenciesInNs, duration, "Failure");
            summary += statistics(aggregateInNs, duration, "Overall");
        }

        if (stop.get()) {
            summary += "WARNING: some worker threads have encountered unexpected errors, check logs!\n";
            return ResponseEntity.internalServerError().body(summary);
        }

        return ResponseEntity.ok(summary);
    }

    /**
     * Entry point of a MySQL-only global transaction.
     */
    @PostMapping("/unit-of-work/mysql-only-txn")
    public boolean mysqlOnlyTxn(int branches, int readsPerBranch, int writesPerBranch, int tableSize) throws Throwable {
        try {
            microMysqlService.doWorkTxn(branches, readsPerBranch, writesPerBranch, tableSize);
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

    @PostMapping("/unit-of-work/mysql-only")
    public boolean mysqlOnly(int branches, int readsPerBranch, int writesPerBranch, int tableSize) {
        return microMysqlService.doWork(branches, readsPerBranch, writesPerBranch, tableSize);
    }

    @PostMapping("/branch/mysql")
    public boolean mysqlBranch(int readsPerBranch, int writesPerBranch, int tableSize) {
        try {
            microMysqlService.doBranch(readsPerBranch, writesPerBranch, tableSize);
        } catch (PessimisticLockingFailureException e) {
            // Likely intra-branch deadlock
            return false;
        } catch (CannotCreateTransactionException e) {
            // Likely timeout caused by inter-branch deadlock
            return false;
        }
        return true;
    }

    private void init(int tableSize) throws SQLException {
        long loadStart = System.currentTimeMillis();
        microMysqlService.init(tableSize);
        microPgService.init(tableSize);
        logger.info("Done loading micro benchmark database in {}ms", System.currentTimeMillis() - loadStart);
    }
}
