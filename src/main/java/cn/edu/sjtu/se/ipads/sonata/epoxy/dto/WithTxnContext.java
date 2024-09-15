package cn.edu.sjtu.se.ipads.sonata.epoxy.dto;

public record WithTxnContext<T>(T wrapped, TxnContext txnContext) {
}
