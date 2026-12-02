package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccCommonInput;

public final class OrderStatus {
    private OrderStatus() {
    }

    public static Input makeInput(int warehouseId) {
        return new Input(warehouseId, Routines.randomNumber(1, Constants.DIST_PER_WH),
                CustomerSelector.makeSelector());
    }

    public record Input(int warehouseId, int districtId, CustomerSelector customer) implements TpccCommonInput {
    }
}
