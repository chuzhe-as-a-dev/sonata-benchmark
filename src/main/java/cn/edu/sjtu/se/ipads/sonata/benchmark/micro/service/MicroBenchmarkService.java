package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.BenchmarkService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.time.Duration;
import java.util.Collection;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@Slf4j
public class MicroBenchmarkService extends BenchmarkService {

    private int tableSize;
    private int branchesPerTxn;
    private int readsPerBranch;
    private int writesPerBranch;
    private double skewness;

    public void init(Duration warmUp, Duration measure, Duration coolDown, int concurrency, int pgPercentage, Mode mode,
            int tableSize, int branchesPerTxn, int readsPerBranch, int writesPerBranch, double skewness,
            boolean initDb) {
        init(warmUp, measure, coolDown, concurrency, pgPercentage, mode);

        if (skewness < 0.5 || skewness >= 1.0) {
            throw new IllegalArgumentException(
                    "skewness must be between 0.5 (inclusive) and 1.0 (exclusive) but was " + skewness);
        }

        if ((int) ((1 - skewness) * tableSize) == 0) {
            throw new IllegalArgumentException("skewed access range, (1-skewness)*tableSize, must be greater than 0");
        }

        if ((readsPerBranch + writesPerBranch) * branchesPerTxn * skewness > (int) ((1 - skewness) * tableSize)) {
            throw new IllegalArgumentException(
                    "(reads + writes) * branches * skewness > (1-skewness) * table size, intra-txn conflicts will occur");
        }


        this.tableSize = tableSize;
        this.branchesPerTxn = branchesPerTxn;
        this.readsPerBranch = readsPerBranch;
        this.writesPerBranch = writesPerBranch;
        this.skewness = skewness;

        if (initDb) {
            MultiValueMap<String, String> initParams = new LinkedMultiValueMap<>();
            initParams.add("tables", String.valueOf(branchesPerTxn));
            initParams.add("tableSize", String.valueOf(tableSize));
            initParams.add("drop", String.valueOf(false));
            initParams.add("mode", String.valueOf(mode));
            aggregateClient.post().uri("/micro/init").body(initParams).retrieve().toBodilessEntity();
        }
    }

    @Override
    protected Runnable makeWorker(int workerId, Collection<Long> successLatenciesInNs,
            Collection<Long> failureLatenciesInNs, AtomicBoolean stop, ConcurrentLinkedQueue<String> stopReasons) {
        return () -> {
            long warmUpInMs = warmUp.toMillis();
            long warmUpAndMeasureInMs = warmUp.plus(measure).toMillis();

            long startTimeInMs = System.currentTimeMillis();
            long endTimeInMs = startTimeInMs + warmUp.plus(measure).plus(coolDown).toMillis();

            long nowInMs = System.currentTimeMillis();
            while (nowInMs < endTimeInMs && !stop.get()) {
                MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
                params.add("pgPercentage", String.valueOf(pgPercentage));
                params.add("branches", String.valueOf(branchesPerTxn));
                params.add("readsPerBranch", String.valueOf(readsPerBranch));
                params.add("writesPerBranch", String.valueOf(writesPerBranch));
                params.add("skewness", String.valueOf(skewness));
                params.add("tableSize", String.valueOf(tableSize));

                long t0 = System.nanoTime();
                Boolean ok;

                try {
                    String url;
                    switch (mode) {
                        case NO_TXN -> url = "/micro/unit-of-work";
                        case LOCAL_TXN -> url = "/micro/unit-of-work-local-txn";
                        case GLOBAL_TXN -> url = "/micro/unit-of-work-global-txn";
                        case TICKET -> url = "/micro/unit-of-work-ticket";
                        case EPOXY -> url = "/micro/epoxy/pg/unit-of-work";
                        case SCALAR -> url = "/micro/scalar/pg/unit-of-work";
                        default -> throw new IllegalStateException("Unexpected value: " + mode);
                    }

//                    var client = mode == Mode.EPOXY ? pgRestClient : aggregateClient;
                    var client = pgRestClient;  // just to be in favor of Epoxy & ScalarDB
                    ok = client.post().uri(url).body(params).retrieve().body(Boolean.class);
                    Objects.requireNonNull(ok, "Micro benchmark work unit response body unavailable");
                } catch (Exception e) {
                    log.error("Worker stopped due to error: {}", e.getMessage());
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
    }

    @Override
    protected String runInfo() {
        return "SZ=%d, PG=%d, BR=%d, R=%d, W=%d, SKEW=%.02f".formatted(tableSize, pgPercentage, branchesPerTxn,
                readsPerBranch, writesPerBranch, skewness);
    }

    @Override
    protected void postRun() {
        super.postRun();
        mysqlRestClient.post().uri("/micro/epoxy/mysql/audit").retrieve().toBodilessEntity();
        mysqlRestClient.post().uri("/micro/epoxy/pg/audit").retrieve().toBodilessEntity();
    }
}
