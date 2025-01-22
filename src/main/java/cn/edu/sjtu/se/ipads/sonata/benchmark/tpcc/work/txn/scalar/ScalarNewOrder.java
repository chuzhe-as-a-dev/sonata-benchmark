package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.scalar;

import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.*;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import com.scalar.db.api.Result;
import com.scalar.db.api.TwoPhaseCommitTransaction;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;

import java.util.*;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.TpccRecord.NAMESPACE;


public class ScalarNewOrder extends ScalarTransaction {


    public ScalarNewOrder(DbType dbType, TwoPhaseCommitTransactionManager manager) {
        super(dbType, manager);
    }

    public NewOrder.PrologueResult prologue(String txnId, NewOrder.Context context) throws TransactionException {
        TwoPhaseCommitTransaction transaction = joinTransaction(txnId);

        var warehouseId = context.warehouseId();
        var districtId = context.districtId();
        var customerId = context.customerId();
        var numItems = context.numItems();
        var allLocal = context.allLocal();
        var partitionLocalItems = context.partitionLocalItems();

        // Get warehouse
        Optional<Result> result = transaction.get(Warehouse.createGet(warehouseId));
        if (!result.isPresent()) {
            throw new TransactionException("Warehouse not found", transaction.getId());
        }

        // Get and update district
        result = transaction.get(District.createGet(warehouseId, districtId));
        if (!result.isPresent()) {
            throw new TransactionException("District not found", transaction.getId());
        }
        final int orderId = result.get().getValue(District.KEY_NEXT_O_ID).get().getAsInt();
        int nextOrderId = orderId + 1;
        District district = new District(warehouseId, districtId, nextOrderId);
        transaction.put(district.createPut());

        // Get customer
        result = transaction.get(Customer.createGet(warehouseId, districtId, customerId));
        if (!result.isPresent()) {
            throw new TransactionException("Customer not found", transaction.getId());
        }

        // Insert new-order
        var newOrder = new cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table.NewOrder(warehouseId,
                districtId, orderId);
        transaction.put(newOrder.createPut());

        // Insert order
        Order order = new Order(warehouseId, districtId, orderId, customerId, 0, numItems, allLocal, new Date());
        if (!useTableIndex) {
            order.buildIndexColumn();
        }
        transaction.put(order.createPut());

        // Insert order's secondary index
        if (!isNpOnly && useTableIndex) {
            OrderSecondary orderSecondary = new OrderSecondary(warehouseId, districtId, customerId, orderId);
            transaction.put(orderSecondary.createPut());
        }

        // Handle partition-local items
        var orderLines = handlePartitionItems(transaction, warehouseId, districtId, nextOrderId, partitionLocalItems);

        return new NewOrder.PrologueResult(nextOrderId, orderLines);
    }

    public void epilogue(String txnId, NewOrder.Context context,
            List<cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine> orderLines) throws TransactionException {
        TwoPhaseCommitTransaction transaction = joinTransaction(txnId);

        var warehouseId = context.warehouseId();

        for (var orderLine : orderLines) {
            transaction.put(new OrderLine(warehouseId, orderLine.ol_d_id(), orderLine.ol_o_id(), orderLine.ol_number(),
                    orderLine.ol_supply_w_id(), orderLine.ol_amount(), orderLine.ol_quantity(), orderLine.ol_i_id(),
                    orderLine.ol_dist_info()).createPut());
        }
    }

    public List<cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine> handlePartitionItems(String txnId,
            int orderWarehouseId, int orderDistrictId, int orderId,
            Map<Integer, List<NewOrder.Item>> warehouseItems) throws TransactionException {
        TwoPhaseCommitTransaction transaction = joinTransaction(txnId);
        return handlePartitionItems(transaction, orderWarehouseId, orderDistrictId, orderId, warehouseItems);
    }

    public List<cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine> handlePartitionItems(
            TwoPhaseCommitTransaction transaction, int orderWarehouseId, int orderDistrictId, int orderId,
            Map<Integer, List<NewOrder.Item>> warehouseItems) throws TransactionException {

        var orderLines = new ArrayList<cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine>();

        for (Map.Entry<Integer, List<NewOrder.Item>> entry : warehouseItems.entrySet()) {
            var supplierWarehouseId = entry.getKey();
            var items = entry.getValue();

            for (NewOrder.Item item : items) {
                int ol_i_id = item.itemId();
                int ol_quantity = item.orderQuantity();
                int ol_number = item.orderLineNumber();

                // this may occasionally error and that's ok!
                Stock newStock = getStockQuantityAndMakeOrderLine(transaction, orderWarehouseId, orderDistrictId,
                        orderId, supplierWarehouseId, orderLines, ol_i_id, ol_quantity, ol_number);
                transaction.put(newStock.createPut());
            }
        }

        return orderLines;
    }

    private Stock getStockQuantityAndMakeOrderLine(TwoPhaseCommitTransaction transaction, int w_id, int d_id, int o_id,
            int ol_supply_w_id, List<cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine> orderLines,
            int ol_i_id, int ol_quantity, int ol_number) throws TransactionException {
        // Get item
        var result = transaction.get(Item.createGet(ol_i_id));
        if (!result.isPresent()) {
            throw new ItemNotFoundException(ol_i_id);
        }
        final double itemPrice = result.get().getValue(Item.KEY_PRICE).get().getAsDouble();
        final double amount = ol_quantity * itemPrice;

        // Get and update stock
        result = transaction.get(Stock.createGet(ol_supply_w_id, ol_i_id));
        if (!result.isPresent()) {
            throw new TransactionException("Stock not found", transaction.getId());
        }
        double stockYtd = result.get().getValue(Stock.KEY_YTD).get().getAsDouble() + ol_quantity;
        int stockOrderCount = result.get().getValue(Stock.KEY_ORDER_CNT).get().getAsInt() + 1;
        int stockRemoteCount = result.get().getValue(Stock.KEY_REMOTE_CNT).get().getAsInt();
        int stockQuantity = result.get().getValue(Stock.KEY_QUANTITY).get().getAsInt();
        if (stockQuantity > ol_quantity + 10) {
            stockQuantity -= ol_quantity;
        } else {
            stockQuantity = (stockQuantity - ol_quantity) + 91;
        }
        int remoteIncr = ol_supply_w_id == w_id ? 0 : 1;
        stockRemoteCount += remoteIncr;

        String distInfo = getDistInfo(result, d_id, transaction.getId());

        orderLines.add(new cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine(o_id, d_id, w_id, ol_number,
                ol_i_id, ol_supply_w_id, ol_quantity, null, (float) amount, distInfo));

        return new Stock(ol_supply_w_id, ol_i_id, stockQuantity, stockYtd, stockOrderCount, stockRemoteCount);
    }

    private String getDistInfo(Optional<Result> stock, int districtId,
            String transactionId) throws TransactionException {
        switch (districtId) {
            case 1:
                return stock.get().getValue(Stock.KEY_DISTRICT01).get().getAsString().get();
            case 2:
                return stock.get().getValue(Stock.KEY_DISTRICT02).get().getAsString().get();
            case 3:
                return stock.get().getValue(Stock.KEY_DISTRICT03).get().getAsString().get();
            case 4:
                return stock.get().getValue(Stock.KEY_DISTRICT04).get().getAsString().get();
            case 5:
                return stock.get().getValue(Stock.KEY_DISTRICT05).get().getAsString().get();
            case 6:
                return stock.get().getValue(Stock.KEY_DISTRICT06).get().getAsString().get();
            case 7:
                return stock.get().getValue(Stock.KEY_DISTRICT07).get().getAsString().get();
            case 8:
                return stock.get().getValue(Stock.KEY_DISTRICT08).get().getAsString().get();
            case 9:
                return stock.get().getValue(Stock.KEY_DISTRICT09).get().getAsString().get();
            case 10:
                return stock.get().getValue(Stock.KEY_DISTRICT10).get().getAsString().get();
            default:
                throw new TransactionException("No such district ID", transactionId);
        }
    }

    private TwoPhaseCommitTransaction joinTransaction(String txnId) throws TransactionException {
        TwoPhaseCommitTransaction transaction = manager.join(txnId);
        transaction.withNamespace(NAMESPACE);
        return transaction;
    }

}
