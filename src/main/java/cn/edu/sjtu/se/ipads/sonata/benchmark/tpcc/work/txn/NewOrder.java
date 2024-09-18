package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Order;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.*;
import java.util.function.Function;

@Slf4j
public class NewOrder extends Transaction {
    public record Context(int warehouseId, int districtId, int customerId, int numItems, int allLocal,
                          Map<Integer, List<Item>> partitionLocalItems,
                          Map<Integer, Map<Integer, List<Item>>> partitionRemoteItems) {
    }

    public record StockUpdate(int s_quantity, int ol_quantity, int s_remote_cnt_increment, int ol_i_id,
                              int ol_supply_w_id) {
    }

    public record PartitionWork(int orderWarehouseId, int orderDistrictId, int orderId, int partitionId,
                                Map<Integer, List<Item>> warehouseItems) {
    }

    public record Item(int itemId, int orderQuantity, int orderLineNumber) {
    }

    //language=GenericSQL
    public final String getCustomer = """
            select c_discount, c_last, c_credit
            from %s
            where c_w_id = :c_w_id
              and c_d_id = :c_d_id
              and c_id = :c_id""";

    //language=GenericSQL
    public final String getWarehouse = """
            select w_tax
            from %s
            where w_id = :w_id""";

    //language=GenericSQL
    public final String getDistrict = """
            select d_next_o_id, d_tax
            from %s
            where d_w_id = :d_w_id
              and d_id = :d_id
            for update""";

    //language=GenericSQL
    public final String insertNewOrder = """
            insert into %s (no_o_id, no_d_id, no_w_id)
            values (:no_o_id, :no_d_id, :no_w_id)""";

    //language=GenericSQL
    public final String updateDistrict = """
            update %s
            set d_next_o_id = d_next_o_id + 1
            where d_w_id = :d_w_id
              and d_id = :d_id""";

    //language=GenericSQL
    public final String insertOrder = """
            insert into %s (o_id, o_d_id, o_w_id, o_c_id, o_entry_d, o_ol_cnt, o_all_local)
            values (:o_id, :o_d_id, :o_w_id, :o_c_id, :o_entry_d, :o_ol_cnt, :o_all_local)""";

    //language=GenericSQL
    public final String getItem = """
            select i_price, i_name , i_data
              from %s
             where i_id = :i_id""";

    //language=GenericSQL
    public final String getStock = """
            select s_quantity, s_data,
                   s_dist_01, s_dist_02, s_dist_03, s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_dist_09, s_dist_10
            from %s
            where s_i_id = :s_i_id
              and s_w_id = :s_w_id
            for update""";

    //language=GenericSQL
    public final String updateStock = """
            update %s
            set s_quantity   = :s_quantity,
                s_ytd        = s_ytd + :ol_quantity,
                s_order_cnt  = s_order_cnt + 1,
                s_remote_cnt = s_remote_cnt + :s_remote_cnt_increment
            where s_i_id = :ol_i_id
              and s_w_id = :ol_supply_w_id""";

    //language=GenericSQL
    public final String insertOrderLine = """
            insert into %s (ol_w_id, ol_d_id, ol_o_id, ol_number, ol_i_id, ol_delivery_d, ol_amount, ol_supply_w_id, ol_quantity, ol_dist_info)
            values (:ol_w_id, :ol_d_id, :ol_o_id, :ol_number, :ol_i_id, :ol_delivery_d, :ol_amount, :ol_supply_w_id, :ol_quantity, :ol_dist_info)""";


    public NewOrder(Tables tables, DataSource dataSource) {
        super(tables, dataSource);
    }

    public static Context makeContext(int warehouseId, int numWarehouses, int numPartitions, int remoteItemChance) {
        int partitionId = Routines.getPartitionId(warehouseId, numPartitions);
        int districtId = Routines.randomNumber(1, Constants.DIST_PER_WH);
        int customerId = Routines.getCustomerId();

        int numItems = Routines.randomNumber(5, 15);
        int allLocal = 1;

        // note: a remote item (from a diff warehouse) can still be partition-local
        Map<Integer, List<Item>> partitionLocalItems = new HashMap<>();
        Map<Integer, Map<Integer, List<Item>>> partitionRemoteItems = new HashMap<>();

        for (int orderLineNumber = 1; orderLineNumber <= numItems; orderLineNumber++) {
            int itemId = Routines.getItemId();
            int orderQuantity = Routines.randomNumber(1, 10);

            // we need to cause 1% of the new orders to be rolled back.
            if (orderLineNumber == numItems) {
                if (Routines.randomNumber(1, 100) == 1) {
                    itemId = Constants.INVALID_ITEM_ID;
                }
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

        return new Context(warehouseId, districtId, customerId, numItems, allLocal, partitionLocalItems,
                partitionRemoteItems);
    }

    public void run(int warehouseId, int numWarehouses, int numPartitions, int remoteItemChance,
            Function<PartitionWork, Optional<List<OrderLine>>> remoter) {
        var context = makeContext(warehouseId, numWarehouses, numPartitions, remoteItemChance);

        var districtId = context.districtId();
        var customerId = context.customerId();
        var numItems = context.numItems();
        var allLocal = context.allLocal();
        var partitionLocalItems = context.partitionLocalItems();
        var partitionRemoteItems = context.partitionRemoteItems();

        /*
         * End of input preparation, begin processing
         */

        getCustomer(warehouseId, districtId, customerId);
        getWarehouse(warehouseId);
        int d_next_o_id = getDistrict(warehouseId, districtId);
        updateDistrict(warehouseId, districtId);
        insertOrder(warehouseId, districtId, customerId, numItems, allLocal, d_next_o_id);
        insertNewOrder(warehouseId, districtId, d_next_o_id);

        // Handle partition-local items
        var orderLines = handlePartitionItems(warehouseId, districtId, d_next_o_id, partitionLocalItems);

        // Handle partition-remote items
        for (var entry : partitionRemoteItems.entrySet()) {
            var remoteOrderLines = remoter.apply(
                    new PartitionWork(warehouseId, districtId, d_next_o_id, entry.getKey(), entry.getValue()));
            if (remoteOrderLines.isEmpty()) {
                throw new GlobalTransactionRollbackException("New order abort due to remote order line failure");
            }

            orderLines.addAll(remoteOrderLines.get());
        }

        jdbcTemplate.batchUpdate(insertOrderLine.formatted(tables.orderLine(warehouseId)),
                SqlParameterSourceUtils.createBatch(orderLines));
    }

    // Remote retrieve and update the stock info of remote items
    public List<OrderLine> handlePartitionItems(int orderWarehouseId, int orderDistrictId, int orderId,
            Map<Integer, List<Item>> warehouseItems) {
        var orderLines = new ArrayList<OrderLine>();
        var stockUpdates = new ArrayList<StockUpdate>();

        for (Map.Entry<Integer, List<Item>> entry : warehouseItems.entrySet()) {
            var supplierWarehouseId = entry.getKey();
            var items = entry.getValue();

            for (Item item : items) {
                int ol_i_id = item.itemId;
                int ol_quantity = item.orderQuantity;
                int ol_number = item.orderLineNumber;

                // this may occasionally error and that's ok!
                int s_quantity = getStockQuantityAndMakeOrderLine(orderWarehouseId, orderDistrictId, orderId,
                        supplierWarehouseId, orderLines, ol_i_id, ol_quantity, ol_number);
                stockUpdates.add(new StockUpdate(s_quantity, ol_quantity, 1, ol_i_id, supplierWarehouseId));
            }

            jdbcTemplate.batchUpdate(updateStock.formatted(tables.stock(supplierWarehouseId)),
                    SqlParameterSourceUtils.createBatch(stockUpdates));
        }


        return orderLines;
    }

    private int getStockQuantityAndMakeOrderLine(int w_id, int d_id, int o_id, int ol_supply_w_id,
            ArrayList<OrderLine> orderLines, int ol_i_id, int ol_quantity, int ol_number) {
        float i_price = getItemPrice(ol_supply_w_id, ol_i_id);
        float ol_amount = ol_quantity * i_price;

        Map<String, Object> s = getStock(ol_supply_w_id, ol_i_id);
        int s_quantity = (int) s.get("s_quantity");
        if (s_quantity - ol_quantity >= 10) {
            s_quantity -= ol_quantity;
        } else {
            s_quantity += -ol_quantity + 91;
        }

        String ol_dist_info = getDistInfo(d_id, s);

        orderLines.add(new OrderLine(o_id, d_id, w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, null, ol_amount,
                ol_dist_info));

        return s_quantity;
    }

    private String getDistInfo(int d_id, Map<String, Object> s) {
        return (String) switch (d_id) {
            case 1 -> s.get("s_dist_01");
            case 2 -> s.get("s_dist_02");
            case 3 -> s.get("s_dist_03");
            case 4 -> s.get("s_dist_04");
            case 5 -> s.get("s_dist_05");
            case 6 -> s.get("s_dist_06");
            case 7 -> s.get("s_dist_07");
            case 8 -> s.get("s_dist_08");
            case 9 -> s.get("s_dist_09");
            case 10 -> s.get("s_dist_10");
            default -> null;
        };
    }

    private Map<String, Object> getStock(int ol_supply_w_id, int ol_i_id) {
        return jdbcClient.sql(getStock.formatted(tables.stock(ol_supply_w_id)))
                .param("s_i_id", ol_i_id)
                .param("s_w_id", ol_supply_w_id)
                .query()
                .singleRow();
    }

    private float getItemPrice(int read_from_w_id, int ol_i_id) {
        try {
            var row = jdbcClient.sql(getItem.formatted(tables.item(read_from_w_id)))
                    .param("i_id", ol_i_id)
                    .query()
                    .singleRow();
            return ((BigDecimal) row.get("i_price")).floatValue();
        } catch (IncorrectResultSizeDataAccessException e) {
            throw new ItemNotFoundException(ol_i_id, e);
        }
    }

    private void insertNewOrder(int w_id, int d_id, int o_id) {
        int result = jdbcClient.sql(insertNewOrder.formatted(tables.newOrder(w_id)))
                .paramSource(new cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.NewOrder(o_id, d_id, w_id))
                .update();
        if (result == 0) {
            log.warn("new order not inserted");
        }
    }

    private void insertOrder(int w_id, int d_id, int c_id, int o_ol_cnt, int o_all_local, int o_id) {
        int result = jdbcClient.sql(insertOrder.formatted(tables.order(w_id)))
                .paramSource(new Order(o_id, d_id, w_id, c_id, null, o_ol_cnt, o_all_local,
                        new Timestamp(System.currentTimeMillis())))
                .update();
        if (result == 0) {
            log.warn("open order not inserted");
        }
    }

    private void updateDistrict(int w_id, int d_id) {
        int result = jdbcClient.sql(updateDistrict.formatted(tables.district(w_id)))
                .param("d_w_id", w_id)
                .param("d_id", d_id)
                .update();
        if (result == 0) {
            throw new RuntimeException(
                    "Error!! Cannot update next_order_id on district for d_id=" + d_id + " d_w_id=" + w_id);
        }
    }

    private int getDistrict(int w_id, int d_id) {
        var row = jdbcClient.sql(getDistrict.formatted(tables.district(w_id)))
                .param("d_w_id", w_id)
                .param("d_id", d_id)
                .query()
                .singleRow();
        return (int) row.get("d_next_o_id");
    }

    private void getWarehouse(int w_id) {
        jdbcClient.sql(getWarehouse.formatted(tables.warehouse(w_id))).param("w_id", w_id).query().singleValue();
    }

    private void getCustomer(int w_id, int d_id, int c_id) {
        jdbcClient.sql(getCustomer.formatted(tables.customer(w_id)))
                .param("c_w_id", w_id)
                .param("c_d_id", d_id)
                .param("c_id", c_id)
                .query()
                .singleRow();
    }
}
