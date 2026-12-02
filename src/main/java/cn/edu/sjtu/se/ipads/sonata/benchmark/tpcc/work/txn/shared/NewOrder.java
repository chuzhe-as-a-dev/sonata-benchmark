package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccCommonInput;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class NewOrder {
    private NewOrder() {
    }

    public static Input makeInput(int warehouseId, int numWarehouses, int numPartitions, int remoteItemChance) {
        int partitionId = Routines.getPartitionId(warehouseId, numPartitions);
        int districtId = Routines.randomNumber(1, Constants.DIST_PER_WH);
        int customerId = Routines.getCustomerId();

        int numItems = Routines.randomNumber(5, 15);
        int allLocal = 1;

        // note: a remote item (from a diff warehouse) can still be partition-local
        Map<Integer, List<Item>> partitionLocalItems = new HashMap<>();
        Map<Integer, Map<Integer, List<Item>>> partitionRemoteItems = new HashMap<>();
        Set<Integer> picked = new HashSet<>();

        for (int orderLineNumber = 1; orderLineNumber <= numItems; orderLineNumber++) {
            int itemId = Routines.getItemId();
            while (picked.contains(itemId)) {
                itemId = Routines.getItemId();
            }
            picked.add(itemId);

            int orderQuantity = Routines.randomNumber(1, 10);
            if (orderLineNumber == numItems && Routines.randomNumber(1, 100) == 1) {
                itemId = Constants.INVALID_ITEM_ID;
            }

            Map<Integer, List<Item>> itemMap;
            int supplierWarehouseId;
            if (numPartitions > 1 && Routines.randomNumber(1, 100) <= remoteItemChance) {
                do {
                    supplierWarehouseId = Routines.randomNumber(1, numWarehouses);
                } while (supplierWarehouseId == warehouseId);
                allLocal = 0;

                int supplierPartitionId = Routines.getPartitionId(supplierWarehouseId, numPartitions);
                if (supplierPartitionId == partitionId) {
                    itemMap = partitionLocalItems;
                } else {
                    partitionRemoteItems.putIfAbsent(supplierPartitionId, new HashMap<>());
                    itemMap = partitionRemoteItems.get(supplierPartitionId);
                }
            } else {
                supplierWarehouseId = warehouseId;
                itemMap = partitionLocalItems;
            }

            itemMap.putIfAbsent(supplierWarehouseId, new ArrayList<>());
            itemMap.get(supplierWarehouseId).add(new Item(itemId, orderQuantity, orderLineNumber));
        }

        return new Input(warehouseId, districtId, customerId, numItems, allLocal, partitionLocalItems,
                partitionRemoteItems);
    }

    public static PrologueInput makePrologueInput(Input input) {
        return new PrologueInput(input.warehouseId(), input.districtId(), input.customerId(), input.numItems(),
                input.allLocal(), !input.partitionRemoteItems().isEmpty(), input.partitionLocalItems());
    }

    public static List<PartitionItemsWork> makePartitionItemsWork(Input input, int orderId) {
        return input.partitionRemoteItems().entrySet().stream()
                .map(entry -> new PartitionItemsWork(entry.getKey(),
                        new PartitionItemsInput(input.warehouseId(), input.districtId(), orderId, entry.getValue())))
                .toList();
    }

    public record Input(int warehouseId, int districtId, int customerId, int numItems, int allLocal,
                        Map<Integer, List<Item>> partitionLocalItems,
                        Map<Integer, Map<Integer, List<Item>>> partitionRemoteItems) implements TpccCommonInput {
    }

    public record PrologueInput(int warehouseId, int districtId, int customerId, int numItems, int allLocal,
                                boolean hasPartitionRemoteItems, Map<Integer, List<Item>> partitionLocalItems) {
    }

    public record PrologueResult(int orderId, List<OrderLine> partitionLocalOrderLines) {
    }

    public record PartitionItemsWork(int partitionId, PartitionItemsInput input) {
    }

    public record PartitionItemsInput(int orderWarehouseId, int orderDistrictId, int orderId,
                                      Map<Integer, List<Item>> warehouseItems) {
    }

    public record PartitionItemsResult(List<OrderLine> orderLines) {
    }

    public record EpilogueInput(int warehouseId, List<OrderLine> orderLines) {
    }

    public record Item(int itemId, int orderQuantity, int orderLineNumber) {
    }

}
