package cn.edu.sjtu.se.ipads.sonata.benchmark;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public record RunResult(String warning, double totalRunTimeInSec, Map<String, Entry> entries,
        ThroughputTimeline throughputTimeline) {
    public record Entry(String summary, int totalOps, LatencyInUs latency) {
        static public Entry make(Collection<Long> unsortedLatenciesInNs, Duration measure, String label) {
            List<Long> sortedInUs = unsortedLatenciesInNs.stream().map(i -> i / 1000).sorted().toList();
            int numOp = sortedInUs.size();
            if (numOp > 0) {
                double throughput = 1000.0 * numOp / measure.toMillis();  // in case of fractional seconds
                long average = sortedInUs.stream().reduce(0L, Long::sum) / numOp;
                long p50 = sortedInUs.get((numOp * 50) / 100);
                long p90 = sortedInUs.get((numOp * 90) / 100);
                long p99 = sortedInUs.get((numOp * 99) / 100);
                long max = sortedInUs.getLast();
                var summary = String.format(
                        "[%s] Total Ops: %d, QPS: %.01f, Average: %dμs, p50: %dμs, p99: %dμs, max: %dμs\n",
                        label,
                        numOp,
                        throughput,
                        average,
                        p50,
                        p99,
                        max);
                return new RunResult.Entry(summary, numOp, new RunResult.LatencyInUs(average, p50, p90, p99, max));
            } else {
                return new RunResult.Entry(String.format("[%s] No op done\n", label), numOp, null);
            }
        }
    }

    public record LatencyInUs(long avg, long p50, long p90, long p99, long max) {
    }

    public record ThroughputTimeline(double intervalInSec, List<Double> success,
            List<Double> retryableFailure, List<Double> expectedFailure,
            List<Double> indeterminateOutcome, List<Double> overall) {
    }
}
