package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.dto;

public record WithTxnContext<T>(T wrapped, TxnContext txnContext) {
}
