package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work;

// Unlike BenchBase, the district ID range, [lower, upper] (inclusive at both ends), is used for stock level only, to
// better conform with TPC-C spec.
public record Distribution(int warehouseId, int numWarehouses, int lowerDistrictId, int upperDistrictId,
                           int pgPercentage, int remoteItemChance) {
}
