package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public record WithTxnContext<T>(T wrapped, TxnContext txnContext) {
    public record TxnContext(long txID, long xmin, long xmax, List<Long> activeTransactions,
                             AtomicInteger querySeqNum /* TODO: seq num seems unnecessary */) {

        public <T> WithTxnContext<T> wrap(T toWrap) {
            return new WithTxnContext<>(toWrap, this);
        }

    }
}
