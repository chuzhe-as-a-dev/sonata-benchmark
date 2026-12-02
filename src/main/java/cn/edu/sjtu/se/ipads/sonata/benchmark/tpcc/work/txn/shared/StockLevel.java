package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccCommonInput;

public final class StockLevel {
    private StockLevel() {
    }

    public static Input makeInput(int warehouseId, int lowerDistrictId, int upperDistrictId) {
        int threshold = Routines.randomNumber(10, 20);
        int districtId = Routines.randomNumber(lowerDistrictId, upperDistrictId);
        return new Input(warehouseId, districtId, threshold);
    }

    public record Input(int warehouseId, int districtId, int threshold) implements TpccCommonInput {
    }
}
