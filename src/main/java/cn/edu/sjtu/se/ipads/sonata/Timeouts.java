package cn.edu.sjtu.se.ipads.sonata;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

// The timeouts of a run: the global transaction is given, the rest exceed it by one margin
@Component
public class Timeouts {
    private final double margin;
    private final Duration global;

    public Timeouts(@Value("${sonata.timeout-margin}") double margin,
            @Value("${seata.client.tm.default-global-transaction-timeout}") long globalMillis) {
        this.margin = margin;
        this.global = Duration.ofMillis(globalMillis);
    }

    public Duration global() {
        return global;
    }

    // By when the TC has decided a global transaction begun now, so that a wait on one may end
    public Duration untilGlobalDecided() {
        return beyond(global);
    }

    private Duration beyond(Duration base) {
        return Duration.ofMillis(Math.round(base.toMillis() * (1 + margin)));
    }
}
