package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.BenchmarkService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.time.Duration;
import java.util.Collection;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@Slf4j
public class MicroBenchmarkService extends BenchmarkService {

    private int tableSize;
    private int branchesPerTxn;
    private int readsPerBranch;
    private int writesPerBranch;

    public void init(Duration warmUp, Duration measure, Duration coolDown, int concurrency, int pgPercentage, Mode mode,
            int tableSize, int branchesPerTxn, int readsPerBranch, int writesPerBranch) {
        init(warmUp, measure, coolDown, concurrency, pgPercentage, mode);

        if ((readsPerBranch + writesPerBranch) * branchesPerTxn > tableSize) {
            throw new IllegalArgumentException(
                    "(reads + writes) * branches > table size, intra-txn conflicts will occur");
        }

        this.tableSize = tableSize;
        this.branchesPerTxn = branchesPerTxn;
        this.readsPerBranch = readsPerBranch;
        this.writesPerBranch = writesPerBranch;

        MultiValueMap<String, String> initParams = new LinkedMultiValueMap<>();
        initParams.add("tables", String.valueOf(branchesPerTxn));
        initParams.add("tableSize", String.valueOf(tableSize));
        aggregateClient.post().uri("/micro/init").body(initParams).retrieve().toBodilessEntity();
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
                        case EPOXY -> ok = Boolean.TRUE.equals(pgRestClient.post()
                                .uri("/micro/epoxy/pg/unit-of-work")
                                .body(params)
                                .retrieve()
                                .body(Boolean.class));
                        default -> throw new IllegalStateException("Unexpected value: " + mode);
                    }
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
    protected void postRun() {
        super.postRun();
        mysqlRestClient.post().uri("/micro/epoxy/mysql/audit").retrieve().toBodilessEntity();
        mysqlRestClient.post().uri("/micro/epoxy/pg/audit").retrieve().toBodilessEntity();
    }
}
