package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work;

public record TpccWorkRequest<T>(int numPartitions, int pgPercentage, T input) {
}
