package cn.edu.sjtu.se.ipads.sonata.baselines.scalar;


public record WithTxnId<T>(T wrapped, String txnId) {
}
