package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccCommonInput;

public final class Payment {
    private Payment() {
    }

    public static Input makeInput(int warehouseId, int numWarehouses) {
        int districtId = Routines.randomNumber(1, Constants.DIST_PER_WH);
        float paymentAmount = (float) (Routines.randomNumber(100, 500000) / 100.0);

        int x = numWarehouses > 1 ? Routines.randomNumber(1, 100) : 0;  // same x!
        int customerDistrictId = getCustomerDistrictId(districtId, x);
        int customerWarehouseId = getCustomerWarehouseId(warehouseId, numWarehouses, x);
        return new Input(warehouseId, districtId, paymentAmount, customerDistrictId, customerWarehouseId,
                CustomerSelector.makeSelector());
    }

    private static int getCustomerDistrictId(int districtId, int x) {
        return x <= 85 ? districtId : Routines.randomNumber(1, Constants.DIST_PER_WH);
    }

    private static int getCustomerWarehouseId(int warehouseId, int numWarehouses, int x) {
        if (x <= 85) {
            return warehouseId;
        }
        int customerWarehouseId;
        do {
            customerWarehouseId = Routines.randomNumber(1, numWarehouses);
        } while (customerWarehouseId == warehouseId && numWarehouses > 1);
        return customerWarehouseId;
    }

    public static PrologueInput makePrologueInput(Input input, int numPartitions) {
        int homePartitionId = Routines.getPartitionId(input.warehouseId(), numPartitions);
        int customerPartitionId = Routines.getPartitionId(input.customerWarehouseId(), numPartitions);
        return new PrologueInput(homePartitionId == customerPartitionId, customerPartitionId, input.warehouseId(),
                input.districtId(), input.paymentAmount(), input.customerDistrictId(), input.customerWarehouseId(),
                input.customer());
    }

    public static CustomerHandlingInput makeCustomerHandlingInput(PrologueInput input) {
        return new CustomerHandlingInput(input.customerWarehouseId(), input.customerDistrictId(),
                input.paymentAmount(), input.warehouseId(), input.districtId(), input.customer());
    }

    public static EpilogueInput makeEpilogueInput(PrologueInput input, PrologueResult prologueResult,
            CustomerHandlingResult customerHandlingResult) {
        return new EpilogueInput(input.warehouseId(), input.districtId(), input.paymentAmount(),
                input.customerDistrictId(), input.customerWarehouseId(), customerHandlingResult.customerId(),
                prologueResult.warehouseName(), prologueResult.districtName());
    }

    public record Input(int warehouseId, int districtId, float paymentAmount, int customerDistrictId,
                        int customerWarehouseId, CustomerSelector customer) implements TpccCommonInput {
    }

    public record PrologueInput(boolean partitionLocalCustomer, int customerPartitionId, int warehouseId,
                                int districtId,
                                float paymentAmount, int customerDistrictId, int customerWarehouseId,
                                CustomerSelector customer) {
    }

    public record PrologueResult(String warehouseName, String districtName,
                                 CustomerHandlingResult partitionLocalCustomerResult) {
    }

    public record CustomerHandlingInput(int customerWarehouseId, int customerDistrictId, float paymentAmount,
                                        int paymentWarehouseId, int paymentDistrictId, CustomerSelector customer) {
    }

    public record CustomerHandlingResult(int customerId) {
    }

    public record EpilogueInput(int warehouseId, int districtId, float paymentAmount, int customerDistrictId,
                                int customerWarehouseId, int customerId, String warehouseName,
                                String districtName) {
    }
}
