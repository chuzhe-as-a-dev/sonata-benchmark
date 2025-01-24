package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.scalar;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.District;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.Item;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.Stock;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.Result;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class ScalarStockLevel extends ScalarTransaction {

    private static final int NUM_LATEST_ORDERS = 20;

    public ScalarStockLevel(TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager,
            DistributedTransactionManager distributedTransactionManager) {
        super(twoPhaseCommitTransactionManager, distributedTransactionManager);
    }

    public boolean run(Setup.Worker input) throws TransactionException {
        return runLocally(transaction -> {
            int warehouseId = input.warehouseId();
            int lowerDistrictId = input.lowerDistrictId();
            int upperDistrictId = input.upperDistrictId();

            int threshold = Routines.randomNumber(10, 20);
            int districtId = Routines.randomNumber(lowerDistrictId, upperDistrictId);

            // Get next order ID in the district
            Optional<Result> result = transaction.get(District.createGet(warehouseId, districtId));
            if (!result.isPresent()) {
                throw new TransactionException("District not found", transaction.getId());
            }
            int orderId = result.get().getValue(District.KEY_NEXT_O_ID).get().getAsInt();

            // Get order-lines of the last 20 orders
            List<Result> orderLines = transaction.scan(
                    OrderLine.createScan(warehouseId, districtId, orderId - NUM_LATEST_ORDERS, orderId - 1));

            // Prepare distinct items
            Set<Integer> itemSet = new HashSet<>();
            for (Result line : orderLines) {
                int itemId = line.getValue(OrderLine.KEY_ITEM_ID).get().getAsInt();
                if (itemId != Item.UNUSED_ID) {
                    itemSet.add(itemId);
                }
            }

            // Count items where its stock is below the threshold
            int lowStock = 0;
            for (int itemId : itemSet) {
                Optional<Result> stock = transaction.get(Stock.createGet(warehouseId, itemId));
                if (!stock.isPresent()) {
                    throw new TransactionException("Stock not found", transaction.getId());
                }
                int quantity = stock.get().getValue(Stock.KEY_QUANTITY).get().getAsInt();
                if (quantity < threshold) {
                    lowStock++;
                }
            }
        });
    }

}
