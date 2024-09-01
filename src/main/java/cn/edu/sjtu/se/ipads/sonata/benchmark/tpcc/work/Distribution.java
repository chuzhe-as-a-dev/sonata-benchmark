package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work;

public record Distribution(int warehouseId, int districtLowerId, int districtUpperId, int numWarehouses,
                           int pgPercentage, int remoteItemChance) {
}
