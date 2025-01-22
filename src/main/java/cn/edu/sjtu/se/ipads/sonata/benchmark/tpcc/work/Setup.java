package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work;

// Unlike BenchBase, the district ID range, [lower, upper] (inclusive at both ends), is used for stock level only, to
// better conform with TPC-C spec.
public record Setup(Worker worker, Workload workload) {

    public record Worker(int warehouseId, int lowerDistrictId, int upperDistrictId) {
    }

    public record Workload(int numWarehouses, int numPartitions, int pgPercentage, int remoteItemChance) {
    }

}
