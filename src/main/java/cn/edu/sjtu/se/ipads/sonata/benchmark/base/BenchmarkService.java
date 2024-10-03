package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.RunResult;
import cn.edu.sjtu.se.ipads.sonata.util.Routines;
import lombok.extern.slf4j.Slf4j;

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

@Slf4j
public abstract class BenchmarkService extends OutboundService {
    protected Duration warmUp;
    protected Duration measure;
    protected Duration coolDown;
    protected int concurrency;
    protected int pgPercentage;
    protected Mode mode;

    protected void init(Duration warmUp, Duration measure, Duration coolDown, int concurrency, int pgPercentage,
            Mode mode) {
        if (mode == Mode.TICKET && coolDown.toSeconds() < 5) {
            throw new IllegalArgumentException(
                    "coolDown (currently %d) should be larger than or equal to 5, to give time for deadlock resolution (likely to happen in Ticket mode).".formatted(
                            coolDown.toSeconds()));
        }

        if (pgPercentage < 0 || pgPercentage > 100) {
            throw new IllegalArgumentException("pgPercentage must be between 0 and 100");
        }

        this.warmUp = warmUp;
        this.measure = measure;
        this.coolDown = coolDown;
        this.concurrency = concurrency;
        this.pgPercentage = pgPercentage;
        this.mode = mode;

        if (mode == Mode.EPOXY) {
            pgRestClient.post().uri("/epoxy/pg/enable-gc").retrieve().toBodilessEntity();
        }
    }

    public RunResult run() {
        log.info("Starting a new run: {}", runInfo());

        if (mode == Mode.TICKET) {
            resetTickets();
        }
        prepareDummyTable();

        Collection<Long> successLatenciesInNs = new ConcurrentLinkedQueue<>();
        Collection<Long> failureLatenciesInNs = new ConcurrentLinkedQueue<>();

        long startTimeInMs = System.currentTimeMillis();

        AtomicBoolean stop = new AtomicBoolean(false);
        ConcurrentLinkedQueue<String> stopReasons = new ConcurrentLinkedQueue<>();

        double totalRunTimeInSec;
        try (ExecutorService threadPool = Executors.newFixedThreadPool(concurrency)) {
            for (int workerId = 0; workerId < concurrency; workerId++) {
                threadPool.submit(makeWorker(workerId, successLatenciesInNs, failureLatenciesInNs, stop, stopReasons));
            }
        } finally {
            totalRunTimeInSec = (System.currentTimeMillis() - startTimeInMs) / 1000.0;
        }

        postRun();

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

    protected String runInfo() {
        return "BenchmarkService didn't implement runInfo() method";
    }

    abstract protected Runnable makeWorker(int workerId, Collection<Long> successLatenciesInNs,
            Collection<Long> failureLatenciesInNs, AtomicBoolean stop, ConcurrentLinkedQueue<String> stopReasons);

    public void resetTickets() {
        Routines.timeIt(() -> {
            pgRestClient.post().uri("/helper/reset-tickets/mysql").retrieve().toBodilessEntity();
            pgRestClient.post().uri("/helper/reset-tickets/pg").retrieve().toBodilessEntity();
        }, "resetting tickets", getClass());
    }

    public void prepareDummyTable() {
        Routines.timeIt(() -> {
            mysqlRestClient.post().uri("/helper/populate-dummy-table/mysql").retrieve().toBodilessEntity();
            pgRestClient.post().uri("/helper/populate-dummy-table/pg").retrieve().toBodilessEntity();
        }, "populating dummy table", getClass());
    }

    protected void postRun() {
        if (mode == Mode.EPOXY) {
            pgRestClient.post().uri("/epoxy/pg/disable-gc").retrieve().toBodilessEntity();
        }
    }
}
