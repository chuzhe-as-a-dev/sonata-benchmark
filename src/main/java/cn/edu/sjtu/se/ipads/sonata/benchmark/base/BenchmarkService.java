package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.RunResult;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

public abstract class BenchmarkService extends OutboundService {
    protected Duration warmUp;
    protected Duration measure;
    protected Duration coolDown;
    protected int concurrency;
    protected int pgPercentage;
    protected Mode mode;

    protected void init(Duration warmUp, Duration measure, Duration coolDown, int concurrency, int pgPercentage,
                        Mode mode) {
        if (pgPercentage < 0 || pgPercentage > 100) {
            throw new IllegalArgumentException("pgPercentage must be between 0 and 100");
        }

        this.warmUp = warmUp;
        this.measure = measure;
        this.coolDown = coolDown;
        this.concurrency = concurrency;
        this.pgPercentage = pgPercentage;
        this.mode = mode;
    }

    public RunResult run() {
        Collection<Long> successLatenciesInNs = new ConcurrentLinkedQueue<>();
        Collection<Long> failureLatenciesInNs = new ConcurrentLinkedQueue<>();

        long startTimeInMs = System.currentTimeMillis();
        long endTimeInMs = startTimeInMs + warmUp.plus(measure).plus(coolDown).toMillis();

        AtomicBoolean stop = new AtomicBoolean(false);
        ConcurrentLinkedQueue<String> stopReasons = new ConcurrentLinkedQueue<>();

        double totalRunTimeInSec;
        try (ExecutorService threadPool = Executors.newFixedThreadPool(concurrency)) {
            for (int i = 0; i < concurrency; i++) {
                threadPool.submit(makeWorker(successLatenciesInNs, failureLatenciesInNs, stopReasons, stop));
            }
        } finally {
            totalRunTimeInSec = (System.currentTimeMillis() - startTimeInMs) / 1000.0;
        }

        List<Long> aggregateInNs = Stream.concat(successLatenciesInNs.stream(), failureLatenciesInNs.stream())
                .sorted()
                .toList();
        Map<String, RunResult.Entry> entries = new HashMap<>();
        entries.put("success", RunResult.Entry.make(successLatenciesInNs, measure, "Success"));
        entries.put("failure", RunResult.Entry.make(failureLatenciesInNs, measure, "Failure"));
        entries.put("overall", RunResult.Entry.make(aggregateInNs, measure, "Overall"));

        if (stop.get()) {
            StringBuilder warning = new StringBuilder(
                    "WARNING: some worker threads have encountered unexpected errors:\n");
            var reason = stopReasons.poll();
            while (reason != null) {
                warning.append(reason);
                warning.append("\n");
                reason = stopReasons.poll();
            }

            return new RunResult(warning.toString(), totalRunTimeInSec, entries);
        }

        return new RunResult(null, totalRunTimeInSec, entries);
    }

    abstract protected Runnable makeWorker(Collection<Long> successLatenciesInNs, Collection<Long> failureLatenciesInNs,
                                           ConcurrentLinkedQueue<String> stopReasons, AtomicBoolean stop);
}
