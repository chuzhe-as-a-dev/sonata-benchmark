package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.scalar;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.TpccUtil;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.*;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus;
import com.scalar.db.api.DistributedTransaction;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.Result;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;

import java.util.Date;
import java.util.List;
import java.util.Optional;

public class ScalarOrderStatus extends ScalarTransaction {

    public ScalarOrderStatus(TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager,
            DistributedTransactionManager distributedTransactionManager) {
        super(twoPhaseCommitTransactionManager, distributedTransactionManager);
    }

    public boolean run(OrderStatus.Input input) throws TransactionException {
        return runLocally(transaction -> {
            int warehouseId = input.warehouseId();
            int districtId = input.districtId();
            int customerId;
            if (input.customer().lastName() != null) {
                String lastName = input.customer().lastName();
                if (useTableIndex) {
                    customerId = TpccUtil.getCustomerIdByTableIndex(transaction, warehouseId, districtId, lastName);
                } else {
                    customerId = TpccUtil.getCustomerIdBySecondaryIndex(transaction, warehouseId, districtId, lastName);
                }
            } else {
                customerId = input.customer().id();
            }

            // Get customer
            Optional<Result> result = transaction.get(Customer.createGet(warehouseId, districtId, customerId));
            if (!result.isPresent()) {
                throw new TransactionException("Customer not found", transaction.getId());
            }

            // Find the last order of the customer
            int orderId;
            if (useTableIndex) {
                orderId = getOrderIdByTableIndex(transaction, warehouseId, districtId, customerId);
            } else {
                orderId = getOrderIdBySecondaryIndex(transaction, warehouseId, districtId, customerId);
            }

            // Get order
            result = transaction.get(Order.createGet(warehouseId, districtId, orderId));
            if (!result.isPresent()) {
                throw new TransactionException("Order not found", transaction.getId());
            }

            // Get order-line
            List<Result> orderLines = transaction.scan(OrderLine.createScan(warehouseId, districtId, orderId));
            orderLines.forEach(line -> {
                int supplyWarehouseId = line.getValue(OrderLine.KEY_SUPPLY_W_ID).get().getAsInt();
                int itemId = line.getValue(OrderLine.KEY_ITEM_ID).get().getAsInt();
                int quantity = line.getValue(OrderLine.KEY_QUANTITY).get().getAsInt();
                double amount = line.getValue(OrderLine.KEY_AMOUNT).get().getAsDouble();
                Date deliveryDate = new Date(line.getValue(OrderLine.KEY_DELIVERY_D).get().getAsLong());
            });
        });
    }

    private int getOrderIdByTableIndex(DistributedTransaction tx, int warehouseId, int districtId,
            int customerId) throws TransactionException {
        List<Result> results = tx.scan(OrderSecondary.createScan(warehouseId, districtId, customerId));
        if (results.size() != 1) {
            throw new TransactionException("Invalid scan on order-secondary", tx.getId());
        }
        return results.get(0).getValue(OrderSecondary.KEY_ORDER_ID).get().getAsInt();
    }

    private int getOrderIdBySecondaryIndex(DistributedTransaction tx, int warehouseId, int districtId,
            int customerId) throws TransactionException {
        List<Result> results = tx.scan(Order.createScan(warehouseId, districtId, customerId));
        if (results.size() < 1) {
            throw new TransactionException("Invalid scan on order-secondary", tx.getId());
        }
        results.sort(Order.ORDER_ID_COMPARATOR);
        return results.get(0).getValue(Order.KEY_ID).get().getAsInt();
    }

}
