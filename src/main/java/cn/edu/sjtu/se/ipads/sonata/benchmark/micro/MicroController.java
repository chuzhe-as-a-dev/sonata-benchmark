package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import cn.edu.sjtu.se.ipads.sonata.exception.GracefulTransactionFailure;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.core.exception.TmTransactionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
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
    private final RestClient pgClient;
    private final MicroMysqlService microMysqlService;
    private final MicroPgService microPgService;

    public enum Mode {NO_TXN, TXN}

    public MicroController(MicroMysqlService microMysqlService, MicroPgService microPgService,
                           RestClient.Builder builder, SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                           MicroProperties microProperties) {
        // Used when being requested as db service provider
        this.microMysqlService = microMysqlService;
        this.microPgService = microPgService;

        // avoid global customization
        RestClient.Builder builderClone = builder.clone().requestInterceptor(seataRestTemplateInterceptor);

        // Used when being requested as business logic provider
        this.aggregateClient = builderClone.baseUrl("http://" + microProperties.getAggregateServiceHost() + ":8080")
                .build();
        this.pgClient = builderClone.baseUrl("http://" + microProperties.getPgServiceHost() + ":8080").build();
    }

    public void init(int tableSize) throws SQLException {
        long loadStart = System.currentTimeMillis();
        microMysqlService.init(tableSize);
        microPgService.init(tableSize);
        logger.info("Done loading micro database in {}ms", System.currentTimeMillis() - loadStart);
    }

    @PostMapping("/mysql-only")
    public String runMysql(@RequestParam(defaultValue = "100") int tableSize,
                           @RequestParam(defaultValue = "2") Duration warmUp,
                           @RequestParam(defaultValue = "4") Duration duration,
                           @RequestParam(defaultValue = "2") Duration coolDown,
                           @RequestParam(defaultValue = "16") int concurrency,
                           @RequestParam(defaultValue = "1") int readReqs,
                           @RequestParam(defaultValue = "1") int readsPerReq,
                           @RequestParam(defaultValue = "1") int writeReqs,
                           @RequestParam(defaultValue = "1") int writesPerReq,
                           @RequestParam(defaultValue = "NO_TXN") Mode mode) throws SQLException {
        init(tableSize);

        Collection<Long> successLatenciesInNs = new ConcurrentLinkedQueue<>();
        Collection<Long> failureLatenciesInNs = new ConcurrentLinkedQueue<>();
        long startTimeInMs = System.currentTimeMillis();
        long endTimeInMs = startTimeInMs + warmUp.plus(duration).plus(coolDown).toMillis();

        String summary = "";
        AtomicBoolean stop = new AtomicBoolean(false);

        Runnable worker = () -> {
            long nowInMs = System.currentTimeMillis();
            while (nowInMs < endTimeInMs) {
                if (stop.get()) {
                    break;
                }

                try {
                    MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
                    params.add("readReqs", readReqs);
                    params.add("readsPerReq", readsPerReq);
                    params.add("writeReqs", writeReqs);
                    params.add("writesPerReq", writesPerReq);
                    params.add("tableSize", tableSize);
                    boolean ok;

                    long t0 = System.nanoTime();

                    switch (mode) {
                        case NO_TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                .uri("/micro/mysql/do-rw")
                                .body(params)
                                .retrieve()
                                .body(Boolean.class));
                        case TXN -> ok = Boolean.TRUE.equals(aggregateClient.post()
                                .uri("/micro/mysql/do-rw-txn")
                                .body(params)
                                .retrieve()
                                .body(Boolean.class));
                        default -> throw new IllegalStateException("Unexpected value: " + mode);
                    }

                    long latency = System.nanoTime() - t0;

                    // Record only in measuring period.
                    if (nowInMs - startTimeInMs > warmUp.toMillis() & nowInMs - startTimeInMs < warmUp.plus(duration)
                            .toMillis()) {
                        if (ok) {
                            successLatenciesInNs.add(latency);
                        } else {
                            failureLatenciesInNs.add(latency);
                        }
                    }
                } catch (Exception e) {
                    logger.error("Worker stopped due to error: {}", e.getMessage());
                    stop.set(true);
                    break;
                }

                nowInMs = System.currentTimeMillis();
            }
        };

        try (ExecutorService threadPool = Executors.newFixedThreadPool(concurrency)) {
            for (int i = 0; i < concurrency; i++) {
                threadPool.submit(worker);
            }
        } finally {
            summary += String.format(
                    "[Micro] All queries finished in %.01fs (including %.01fs warm-up and %.01fs cool-down)\n",
                    (System.currentTimeMillis() - startTimeInMs) / 1000.0,
                    warmUp.toMillis() / 1000.0,
                    coolDown.toMillis() / 1000.0);
            summary += String.format("[Micro] Duration: %.01fs, Concurrency: %d, Mode: %s ========\n",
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
        }

        return summary;
    }

    @PostMapping("/mysql/do-rw-txn")
    public boolean mysqlRwTxn(int readReqs, int readsPerReq, int writeReqs, int writesPerReq,
                              int tableSize) throws Throwable {
        try {
            microMysqlService.doRwTxn(readReqs, readsPerReq, writeReqs, writesPerReq, tableSize);
        } catch (GracefulTransactionFailure e) {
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

    @PostMapping("/mysql/do-rw")
    public boolean mysqlRw(int readReqs, int readsPerReq, int writeReqs, int writesPerReq, int tableSize) {
        return microMysqlService.doRw(readReqs, readsPerReq, writeReqs, writesPerReq, tableSize);
    }

    @GetMapping("/mysql/do-read")
    public boolean mysqlDoRead(int readNum, int tableSize) {
        try {
            microMysqlService.doRead(readNum, tableSize);
        } catch (PessimisticLockingFailureException e) {
            // Likely intra-branch deadlock
            return false;
        } catch (CannotCreateTransactionException e) {
            // Likely timeout caused by inter-branch deadlock
            return false;
        }
        return true;
    }

    @PostMapping("/mysql/do-write")
    public boolean mysqlDoWrite(int writeNum, int tableSize) {
        try {
            microMysqlService.doWrite(writeNum, tableSize);
        } catch (PessimisticLockingFailureException e) {
            // Likely intra-branch deadlock
            return false;
        } catch (CannotCreateTransactionException e) {
            // Likely timeout caused by inter-branch deadlock
            return false;
        }
        return true;
    }
}
