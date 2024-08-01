package cn.edu.sjtu.se.ipads.sonata.benchmark;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

public class Utils {

    static public String statistics(Collection<Long> unsortedLatenciesInNs, Duration duration, String label) {
        List<Long> sortedInUs = unsortedLatenciesInNs.stream().map(i -> i / 1000).sorted().toList();
        int numOp = sortedInUs.size();
        if (numOp > 0) {
            long average = sortedInUs.stream().reduce(0L, Long::sum) / numOp;
            double throughput = 1000.0 * numOp / duration.toMillis();  // in case of fractional seconds
            long p50 = sortedInUs.get(numOp / 2);
            long p99 = sortedInUs.get((numOp * 99) / 100);
            long max = sortedInUs.getLast();
            return String.format("[%s] Total Ops: %d, QPS: %.01f, Average: %dμs, p50: %dμs, p99: %dμs, max: %dμs\n",
                    label,
                    numOp,
                    throughput,
                    average,
                    p50,
                    p99,
                    max);
        } else {
            return String.format("[%s] No op done\n", label);
        }
    }
}
