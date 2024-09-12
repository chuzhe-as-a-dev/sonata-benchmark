package cn.edu.sjtu.se.ipads.sonata.epoxy;

public record WithTxnContext<T>(PgTxnContext.TxnContext context, T wrapped) {
}
