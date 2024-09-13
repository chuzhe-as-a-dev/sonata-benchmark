package cn.edu.sjtu.se.ipads.sonata.epoxy.dto;

import cn.edu.sjtu.se.ipads.sonata.epoxy.TxnContext;

public record WithTxnContext<T>(TxnContext context, T wrapped) {
}
