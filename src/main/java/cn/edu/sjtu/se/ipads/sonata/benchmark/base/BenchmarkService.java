package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.Timeouts;
import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.RunResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import java.util.stream.Stream;

@Slf4j
public abstract class BenchmarkService<W> extends OutboundService {
    protected Duration warmUp;
    protected Duration measure;
    protected Duration interval;
    protected int pgPercentage;
    protected Mode mode;
    private Timeouts timeouts;
    private Duration retryDelay;

    @Autowired
    public final void setTimeouts(Timeouts timeouts) {
        this.timeouts = timeouts;
    }

    @Autowired
    public final void setRetryDelay(@Value("${sonata.retry-delay}") Duration retryDelay) {
        this.retryDelay = retryDelay;
    }

    protected void init(Duration warmUp, Duration measure, Duration interval, int pgPercentage, Mode mode) {
        if (warmUp.isNegative()) {
            throw new IllegalArgumentException("warmUp must not be negative");
        }
        if (measure.isZero() || measure.isNegative()) {
            throw new IllegalArgumentException("measure must be greater than 0");
        }
        if (pgPercentage < 0 || pgPercentage > 100) {
            throw new IllegalArgumentException("pgPercentage must be between 0 and 100");
        }
        if (interval.isZero() || interval.isNegative()) {
            throw new IllegalArgumentException("interval must be greater than 0");
        }
        try {
            interval.toNanos();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("interval is too large", e);
        }

        this.warmUp = warmUp;
        this.measure = measure;
        this.interval = interval;
        this.pgPercentage = pgPercentage;
        this.mode = mode;

        if (mode == Mode.EPOXY) {
            pgRestClient.post().uri("/epoxy/pg/enable-gc").retrieve().toBodilessEntity();
        }
    }

    public RunResult run(Integer concurrency, Integer offeredLoad) {
        log.info("Starting a new run (concurrency={}, offeredLoad={}): {}", concurrency, offeredLoad, runInfo());

        if (mode == Mode.TICKET) {
            resetTickets();
        }
        prepareDummyTable();

        Map<AttemptOutcome, Collection<Long>> latenciesInNs = new EnumMap<>(AttemptOutcome.class);
        Map<AttemptOutcome, Map<Long, LongAdder>> timelineCounts = new EnumMap<>(AttemptOutcome.class);
        for (AttemptOutcome outcome : AttemptOutcome.values()) {
            latenciesInNs.put(outcome, new ConcurrentLinkedQueue<>());
            timelineCounts.put(outcome, new ConcurrentHashMap<>());
        }

        long startTimeInNs = System.nanoTime();
        RunTiming timing = new RunTiming(startTimeInNs, startTimeInNs + warmUp.toNanos(),
                startTimeInNs + warmUp.plus(measure).toNanos(), interval.toNanos(), timelineCounts);
        // Every workflow in flight has settled once the global transactions begun by the measure's end have
        Duration drain = timeouts.untilGlobalDecided();
        long drainDeadlineInNs = timing.measureEndInNs() + drain.toNanos();

        AtomicBoolean stop = new AtomicBoolean(false);
        ConcurrentLinkedQueue<String> stopReasons = new ConcurrentLinkedQueue<>();

        ExecutorService threadPool = concurrency != null
                ? startClosedLoop(concurrency, latenciesInNs, stop, stopReasons, timing)
                : startOpenLoop(offeredLoad, latenciesInNs, stop, stopReasons, timing);
        threadPool.shutdown();

        boolean timelineSnapshotSafe = true;
        try {
            long remainingDrainBudgetInNs = Math.max(0, drainDeadlineInNs - System.nanoTime());
            if (!threadPool.awaitTermination(remainingDrainBudgetInNs, TimeUnit.NANOSECONDS)) {
                stop.set(true);
                stopReasons.add("Drain timed out after %s".formatted(drain));
                threadPool.shutdownNow();
                if (!threadPool.awaitTermination(1, TimeUnit.SECONDS)) {
                    timelineSnapshotSafe = false;
                    stopReasons.add("Worker threads did not stop within the cleanup grace period");
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            stop.set(true);
            timelineSnapshotSafe = false;
            stopReasons.add("Benchmark interrupted while draining");
            threadPool.shutdownNow();
        }
        long totalRunTimeInNs = System.nanoTime() - startTimeInNs;
        double totalRunTimeInSec = totalRunTimeInNs / 1_000_000_000.0;

        postRun();

        List<Long> aggregateInNs = latenciesInNs.values().stream().flatMap(Collection::stream)
                .sorted()
                .toList();
        Map<String, RunResult.Entry> entries = new HashMap<>();
        entries.put("success", RunResult.Entry.make(latenciesInNs.get(AttemptOutcome.SUCCESS), measure, "OK"));
        entries.put("retryableFailure", RunResult.Entry.make(
                latenciesInNs.get(AttemptOutcome.RETRYABLE_FAILURE), measure, "Retryable Failure"));
        entries.put("expectedFailure", RunResult.Entry.make(
                latenciesInNs.get(AttemptOutcome.EXPECTED_FAILURE), measure, "Expected Failure"));
        entries.put("indeterminateOutcome", RunResult.Entry.make(
                latenciesInNs.get(AttemptOutcome.INDETERMINATE_OUTCOME), measure, "Indeterminate Outcome"));
        entries.put("overall", RunResult.Entry.make(aggregateInNs, measure, "Overall"));
        RunResult.ThroughputTimeline throughputTimeline = timelineSnapshotSafe
                ? makeThroughputTimeline(timelineCounts, interval, totalRunTimeInNs)
                : null;

        if (stop.get()) {
            StringBuilder warning = new StringBuilder(
                    "WARNING: some worker threads have encountered unexpected errors:\n");
            var reason = stopReasons.poll();
            while (reason != null) {
                warning.append(reason);
                warning.append("\n");
                reason = stopReasons.poll();
            }

            return new RunResult(warning.toString(), totalRunTimeInSec, entries, throughputTimeline);
        }

        return new RunResult(null, totalRunTimeInSec, entries, throughputTimeline);
    }

    protected String runInfo() {
        return "BenchmarkService didn't implement runInfo() method";
    }

    protected abstract W makeWork(int workerId);

    protected abstract AttemptOutcome attempt(W work);

    // Hands the workflow to its entry service and waits for its outcome
    protected AttemptOutcome attemptWorkflow(RestClient entry, String url, Object body) {
        try {
            AttemptOutcome outcome = entry.post().uri(url).body(body).retrieve().body(AttemptOutcome.class);
            return Objects.requireNonNull(outcome, () -> "No outcome in the reply to " + url);
        } catch (RuntimeException e) {
            if (!Outcomes.isPeerUnresponsive(e)) {
                throw e;
            }
            // A request whose reply is lost may have run, but all the client can do is restart from scratch
            backOff();
            return AttemptOutcome.RETRYABLE_FAILURE;
        }
    }

    // Before restarting a workflow whose entry service was unresponsive, which is likely to remain so for a while
    private void backOff() {
        try {
            Thread.sleep(retryDelay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while backing off", e);
        }
    }

    // One worker per unit of concurrency, each a virtual thread that blocks on its workflow's HTTP calls
    private ExecutorService startClosedLoop(int concurrency, Map<AttemptOutcome, Collection<Long>> latenciesInNs,
            AtomicBoolean stop, ConcurrentLinkedQueue<String> stopReasons, RunTiming timing) {
        ExecutorService threadPool = Executors.newVirtualThreadPerTaskExecutor();
        for (int workerId = 0; workerId < concurrency; workerId++) {
            int id = workerId;
            threadPool.submit(() -> {
                while (timing.acceptsNewWork() && !stop.get()) {
                    runWorkflow(id, latenciesInNs, stop, stopReasons, timing);
                }
            });
        }
        return threadPool;
    }

    private ExecutorService startOpenLoop(int offeredLoad, Map<AttemptOutcome, Collection<Long>> latenciesInNs,
            AtomicBoolean stop, ConcurrentLinkedQueue<String> stopReasons, RunTiming timing) {
        ExecutorService threadPool = Executors.newVirtualThreadPerTaskExecutor();
        long periodInNs = 1_000_000_000L / offeredLoad;
        int arrival = 0;
        for (long due = timing.runStartInNs(); due < timing.measureEndInNs() && !stop.get(); due += periodInNs) {
            // A late arrival is issued right away, so the arrival rate catches up with the schedule.
            for (long wait = due - System.nanoTime(); wait > 0; wait = due - System.nanoTime()) {
                LockSupport.parkNanos(wait);
            }
            int id = arrival++;
            threadPool.submit(() -> runWorkflow(id, latenciesInNs, stop, stopReasons, timing));
        }
        return threadPool;
    }

    private void runWorkflow(int workerId, Map<AttemptOutcome, Collection<Long>> latenciesInNs, AtomicBoolean stop,
            ConcurrentLinkedQueue<String> stopReasons, RunTiming timing) {
        W work = makeWork(workerId);
        AttemptOutcome result;
        do {
            long t0 = System.nanoTime();

            try {
                result = attempt(work);
            } catch (Exception e) {
                log.error("Worker stopped due to error: {}", e.getMessage());
                stop.set(true);
                stopReasons.add(e.toString());
                return;
            }

            long completionTimeInNs = System.nanoTime();
            long latency = completionTimeInNs - t0;
            timing.recordTimeline(result, completionTimeInNs);
            if (timing.shouldRecord(completionTimeInNs)) {
                latenciesInNs.get(result).add(latency);
            }
        } while (result == AttemptOutcome.RETRYABLE_FAILURE && timing.acceptsNewWork() && !stop.get());
    }

    static RunResult.ThroughputTimeline makeThroughputTimeline(
            Map<AttemptOutcome, Map<Long, LongAdder>> timelineCounts, Duration interval, long totalRunTimeInNs) {
        long intervalInNs = interval.toNanos();
        long bucketCount = Math.ceilDiv(totalRunTimeInNs, intervalInNs);
        Map<AttemptOutcome, List<Double>> throughputs = new EnumMap<>(AttemptOutcome.class);
        for (AttemptOutcome outcome : AttemptOutcome.values()) {
            Map<Long, LongAdder> counts = timelineCounts.get(outcome);
            throughputs.put(outcome, LongStream.range(0, bucketCount)
                    .mapToDouble(bucket -> 1_000_000_000.0 * countAt(counts, bucket) / intervalInNs)
                    .boxed()
                    .toList());
        }
        List<Double> overall = LongStream.range(0, bucketCount)
                .mapToDouble(bucket -> Stream.of(AttemptOutcome.values())
                        .mapToLong(outcome -> countAt(timelineCounts.get(outcome), bucket))
                        .sum() * 1_000_000_000.0 / intervalInNs)
                .boxed()
                .toList();
        return new RunResult.ThroughputTimeline(intervalInNs / 1_000_000_000.0,
                throughputs.get(AttemptOutcome.SUCCESS),
                throughputs.get(AttemptOutcome.RETRYABLE_FAILURE),
                throughputs.get(AttemptOutcome.EXPECTED_FAILURE),
                throughputs.get(AttemptOutcome.INDETERMINATE_OUTCOME), overall);
    }

    private static long countAt(Map<Long, LongAdder> counts, long bucket) {
        LongAdder count = counts.get(bucket);
        return count == null ? 0 : count.sum();
    }

    private record RunTiming(long runStartInNs, long measureStartInNs, long measureEndInNs,
            long intervalInNs, Map<AttemptOutcome, Map<Long, LongAdder>> timelineCounts) {
        public boolean acceptsNewWork() {
            return System.nanoTime() < measureEndInNs;
        }

        public boolean shouldRecord(long completionTimeInNs) {
            return completionTimeInNs >= measureStartInNs && completionTimeInNs < measureEndInNs;
        }

        public void recordTimeline(AttemptOutcome outcome, long completionTimeInNs) {
            long bucket = (completionTimeInNs - runStartInNs) / intervalInNs;
            timelineCounts.get(outcome).computeIfAbsent(bucket, ignored -> new LongAdder()).increment();
        }
    }

    public void resetTickets() {
        Routines.timeIt(() -> {
            resetTickets(mysqlRestClient, "mysql", ticketPartitions(false));
            resetTickets(pgRestClient, "pg", ticketPartitions(true));
        }, "resetting tickets", getClass());
    }

    protected abstract List<Integer> ticketPartitions(boolean pg);

    private void resetTickets(RestClient client, String database,
            List<Integer> partitionIds) {
        if (partitionIds.isEmpty()) {
            return;
        }
        String ids = partitionIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        client.post().uri("/ticket/reset/" + database + "?partitionIds=" + ids)
                .retrieve().toBodilessEntity();
    }

    public void prepareDummyTable() {
        Routines.timeIt(() -> {
            mysqlRestClient.post().uri("/sonata/populate-dummy-table/mysql").retrieve().toBodilessEntity();
            pgRestClient.post().uri("/sonata/populate-dummy-table/pg").retrieve().toBodilessEntity();
        }, "populating dummy table", getClass());
    }

    protected void postRun() {
        if (mode == Mode.EPOXY) {
            pgRestClient.post().uri("/epoxy/pg/disable-gc").retrieve().toBodilessEntity();
        }
    }
}
