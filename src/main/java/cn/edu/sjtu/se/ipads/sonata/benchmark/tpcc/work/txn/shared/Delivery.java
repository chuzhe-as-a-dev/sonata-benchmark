package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccCommonInput;

public final class Delivery {
    private Delivery() {
    }

    public static Input makeInput(int warehouseId) {
        return new Input(warehouseId, Routines.randomNumber(1, 10));
    }

    public record Input(int warehouseId, int carrierId) implements TpccCommonInput {
    }
}
