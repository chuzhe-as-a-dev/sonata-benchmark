package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import org.apache.commons.lang3.tuple.Pair;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class NewOrder {
    private static final Logger logger = LoggerFactory.getLogger(NewOrder.class);

    public record StockUpdate(int s_quantity, int ol_quantity, int s_remote_cnt_increment, int ol_i_id,
                              int ol_supply_w_id) {
    }

    public record RemoteWork(int supplierWarehouseId, int orderWarehouseId, int orderDistrictId, Integer orderId,
                             List<RemoteItem> remoteItems) {
    }

    public record RemoteItem(int itemID, int orderQuantity, int orderLineNumber) {
    }

    static public Pair<List<OrderLine>, List<RemoteWork>> runPt1(Distribution dist,
                                                                 JdbcClient jdbcClient,
                                                                 NamedParameterJdbcTemplate jdbcTemplate) {
        int districtID = Routines.randomNumber(dist.districtLowerId(), dist.districtUpperId());
        int customerID = Routines.getCustomerID();

        int numItems = Routines.randomNumber(5, 15);
        int allLocal = 1;

        List<Integer> itemIDs = new ArrayList<>(numItems);
        List<Integer> orderQuantities = new ArrayList<>(numItems);
        List<Integer> orderLineNumbers = new ArrayList<>(numItems);
        Map<Integer, List<RemoteItem>> remoteItems = new HashMap<>();  // supply_w_id -> details

        for (int orderLineNumber = 0; orderLineNumber < numItems; orderLineNumber++) {
            int itemId = Routines.getItemID();
            int orderQuantity = Routines.randomNumber(1, 10);

            if (Routines.randomNumber(1, 100) > 1) {
                itemIDs.add(itemId);
                orderQuantities.add(orderQuantity);
                orderLineNumbers.add(orderLineNumber);
            } else {
                int supplierWarehouseID;
                do {
                    supplierWarehouseID = Routines.randomNumber(1, dist.numWarehouses());
                } while (supplierWarehouseID == dist.warehouseId() && dist.numWarehouses() > 1);
                allLocal = 0;

                if (!remoteItems.containsKey(supplierWarehouseID)) {
                    remoteItems.put(supplierWarehouseID, new ArrayList<>());
                }
                remoteItems.get(supplierWarehouseID).add(new RemoteItem(itemId, orderQuantity, orderLineNumber));
            }
        }

        // we need to cause 1% of the new orders to be rolled back.
        if (Routines.randomNumber(1, 100) == 1) {
            if (!itemIDs.isEmpty()) {
                itemIDs.set(itemIDs.size() - 1, Constants.INVALID_ITEM_ID);
            }
        }

        var orderIdAndOrderLines = newOrderLocalPt1(dist.warehouseId(),
                districtID,
                customerID,
                numItems,
                allLocal,
                itemIDs,
                orderQuantities,
                orderLineNumbers,
                jdbcClient,
                jdbcTemplate);

        // Order id is only available after pt1
        List<RemoteWork> remoteWorks = new ArrayList<>();
        for (var entry : remoteItems.entrySet()) {
            remoteWorks.add(new RemoteWork(entry.getKey(),
                    dist.warehouseId(),
                    districtID,
                    orderIdAndOrderLines.getLeft(),
                    entry.getValue()));
        }

        return Pair.of(orderIdAndOrderLines.getRight(), remoteWorks);
    }

    // Pt1 processes the local order line item and return order id & line item info for pt2 to do insert
    private static Pair<Integer, List<OrderLine>> newOrderLocalPt1(int w_id,
                                                                   int d_id,
                                                                   int c_id,
                                                                   int o_ol_cnt,
                                                                   int o_all_local,
                                                                   List<Integer> itemIDs,
                                                                   List<Integer> orderQuantities,
                                                                   List<Integer> orderLineNumbers,
                                                                   JdbcClient jdbcClient,
                                                                   NamedParameterJdbcTemplate jdbcTemplate) {
        getCustomer(jdbcClient, w_id, d_id, c_id);
        getWarehouse(jdbcClient, w_id);
        int d_next_o_id = getDistrict(jdbcClient, w_id, d_id);
        updateDistrict(jdbcClient, w_id, d_id);
        insertOpenOrder(jdbcClient, w_id, d_id, c_id, o_ol_cnt, o_all_local, d_next_o_id);
        insertNewOrder(jdbcClient, w_id, d_id, d_next_o_id);

        var orderLines = new ArrayList<OrderLine>();
        var stockUpdates = new ArrayList<StockUpdate>();

        for (int i = 0; i < itemIDs.size(); i++) {
            int ol_i_id = itemIDs.get(i);
            int ol_quantity = orderQuantities.get(i);
            int ol_number = orderLineNumbers.get(i);

            // this may occasionally error and that's ok!
            int s_quantity = getStockQuantityAndMakeOrderLine(jdbcClient,
                    w_id,
                    d_id,
                    d_next_o_id,
                    w_id,
                    orderLines,
                    ol_i_id,
                    ol_quantity,
                    ol_number);
            stockUpdates.add(new StockUpdate(s_quantity, ol_quantity, 0, ol_i_id, w_id));
        }

        jdbcTemplate.batchUpdate("""
                        UPDATE tpcc_stock
                          SET S_QUANTITY   = :s_quantity,
                              S_YTD        = S_YTD + :ol_quantity,
                              S_ORDER_CNT  = S_ORDER_CNT + 1,
                              S_REMOTE_CNT = S_REMOTE_CNT + :s_remote_cnt_increment
                        WHERE S_I_ID = :ol_i_id AND S_W_ID = :ol_supply_w_id""",
                SqlParameterSourceUtils.createBatch(stockUpdates));

        return Pair.of(d_next_o_id, orderLines);
    }

    // Pt2 inserts order line rows, with district info potentially retrieved from remote stock
    public static void newOrderLocalPt2(List<OrderLine> orderLines, NamedParameterJdbcTemplate jdbcTemplate) {
        jdbcTemplate.batchUpdate("""
                        INSERT INTO tpcc_order_line (ol_w_id, ol_d_id, ol_o_id, ol_number, ol_i_id, ol_delivery_d, ol_amount, ol_supply_w_id, ol_quantity, ol_dist_info)
                        VALUES (:ol_w_id, :ol_d_id, :ol_o_id, :ol_number, :ol_i_id, :ol_delivery_d, :ol_amount, :ol_supply_w_id, :ol_quantity, :ol_dist_info)""",
                SqlParameterSourceUtils.createBatch(orderLines));
    }

    // Remote retrieve and update the stock info of remote items
    public static List<OrderLine> newOrderRemote(RemoteWork remoteWork,
                                                 JdbcClient jdbcClient,
                                                 NamedParameterJdbcTemplate jdbcTemplate) {
        int w_id = remoteWork.orderWarehouseId;
        int d_id = remoteWork.orderDistrictId;
        int o_id = remoteWork.orderId;
        int ol_supply_w_id = remoteWork.supplierWarehouseId;
        List<RemoteItem> remoteItems = remoteWork.remoteItems;

        var orderLines = new ArrayList<OrderLine>();
        var stockUpdates = new ArrayList<StockUpdate>();

        for (RemoteItem item : remoteItems) {
            int ol_i_id = item.itemID;
            int ol_quantity = item.orderQuantity;
            int ol_number = item.orderLineNumber;

            // this may occasionally error and that's ok!
            int s_quantity = getStockQuantityAndMakeOrderLine(jdbcClient,
                    w_id,
                    d_id,
                    o_id,
                    ol_supply_w_id,
                    orderLines,
                    ol_i_id,
                    ol_quantity,
                    ol_number);
            stockUpdates.add(new StockUpdate(s_quantity, ol_quantity, 1, ol_i_id, w_id));
        }

        jdbcTemplate.batchUpdate("""
                        UPDATE tpcc_stock
                          SET S_QUANTITY   = :s_quantity,
                              S_YTD        = S_YTD + :ol_quantity,
                              S_ORDER_CNT  = S_ORDER_CNT + 1,
                              S_REMOTE_CNT = S_REMOTE_CNT + :s_remote_cnt_increment
                        WHERE S_I_ID = :ol_i_id AND S_W_ID = :ol_supply_w_id""",
                SqlParameterSourceUtils.createBatch(stockUpdates));

        return orderLines;
    }

    private static int getStockQuantityAndMakeOrderLine(JdbcClient jdbcClient,
                                                        int w_id,
                                                        int d_id,
                                                        int o_id,
                                                        int ol_supply_w_id,
                                                        ArrayList<OrderLine> orderLines,
                                                        int ol_i_id,
                                                        int ol_quantity,
                                                        int ol_number) {
        float i_price = getItemPrice(jdbcClient, ol_i_id);
        float ol_amount = ol_quantity * i_price;

        Map<String, Object> s = getStock(jdbcClient, ol_supply_w_id, ol_i_id);
        int s_quantity = (int) s.get("S_QUANTITY");
        if (s_quantity - ol_quantity >= 10) {
            s_quantity -= ol_quantity;
        } else {
            s_quantity += -ol_quantity + 91;
        }

        String ol_dist_info = getDistInfo(d_id, s);

        orderLines.add(new OrderLine(w_id,
                d_id,
                o_id,
                ol_number,
                ol_i_id,
                ol_supply_w_id,
                ol_quantity,
                null,
                ol_amount,
                ol_dist_info));

        return s_quantity;
    }

    private static String getDistInfo(int d_id, Map<String, Object> s) {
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

    private static Map<String, Object> getStock(JdbcClient jdbcClient, int ol_supply_w_id, int ol_i_id) {
        return jdbcClient.sql("""
                        SELECT S_QUANTITY, S_DATA, S_DIST_01, S_DIST_02, S_DIST_03, S_DIST_04, S_DIST_05,
                               S_DIST_06, S_DIST_07, S_DIST_08, S_DIST_09, S_DIST_10
                        FROM tpcc_stock
                        WHERE S_I_ID = ? AND S_W_ID = ? FOR UPDATE""")
                .param(1, ol_i_id)
                .param(2, ol_supply_w_id)
                .query()
                .singleRow();
    }

    private static float getItemPrice(JdbcClient jdbcClient, int ol_i_id) {
        try {
            var row = jdbcClient.sql("SELECT I_PRICE, I_NAME , I_DATA FROM tpcc_item WHERE I_ID = ?")
                    .param(1, ol_i_id)
                    .query()
                    .singleRow();
            return ((BigDecimal) row.get("I_PRICE")).floatValue();
        } catch (DataRetrievalFailureException e) {
            throw new GlobalTransactionAbort("EXPECTED new order rollback: I_ID=" + ol_i_id + " not found!");
        }
    }

    private static void insertNewOrder(JdbcClient jdbcClient, int w_id, int d_id, int o_id) {
        int result = jdbcClient.sql("INSERT INTO tpcc_new_order (NO_O_ID, NO_D_ID, NO_W_ID) VALUES ( ?, ?, ?)")
                .param(1, o_id)
                .param(2, d_id)
                .param(3, w_id)
                .update();
        if (result == 0) {
            logger.warn("new order not inserted");
        }
    }

    private static void insertOpenOrder(JdbcClient jdbcClient,
                                        int w_id,
                                        int d_id,
                                        int c_id,
                                        int o_ol_cnt,
                                        int o_all_local,
                                        int o_id) {
        int result = jdbcClient.sql("""
                        INSERT INTO tpcc_order (O_ID, O_D_ID, O_W_ID, O_C_ID, O_ENTRY_D, O_OL_CNT, O_ALL_LOCAL)
                        VALUES (?, ?, ?, ?, ?, ?, ?)""")
                .param(1, o_id)
                .param(2, d_id)
                .param(3, w_id)
                .param(4, c_id)
                .param(5, new Timestamp(System.currentTimeMillis()))
                .param(6, o_ol_cnt)
                .param(7, o_all_local)
                .update();
        if (result == 0) {
            logger.warn("open order not inserted");
        }
    }

    private static void updateDistrict(JdbcClient jdbcClient, int w_id, int d_id) {
        int result = jdbcClient.sql("""
                UPDATE tpcc_district
                SET D_NEXT_O_ID = D_NEXT_O_ID + 1
                WHERE D_W_ID = ? AND D_ID = ?""").param(1, w_id).param(2, d_id).update();
        if (result == 0) {
            throw new RuntimeException("Error!! Cannot update next_order_id on district for D_ID=" + d_id + " D_W_ID=" + w_id);
        }
    }

    private static int getDistrict(JdbcClient jdbcClient, int w_id, int d_id) {
        var row = jdbcClient.sql("""
                SELECT D_NEXT_O_ID, D_TAX
                FROM tpcc_district
                WHERE D_W_ID = ? AND D_ID = ? FOR UPDATE""").param(1, w_id).param(2, d_id).query().singleRow();
        return (int) row.get("D_NEXT_O_ID");
    }

    private static void getWarehouse(JdbcClient jdbcClient, int w_id) {
        jdbcClient.sql("SELECT W_TAX FROM tpcc_warehouse WHERE W_ID = ?").param(1, w_id).query().singleValue();
    }

    private static void getCustomer(JdbcClient jdbcClient, int w_id, int d_id, int c_id) {
        jdbcClient.sql("""
                        SELECT C_DISCOUNT, C_LAST, C_CREDIT
                        FROM tpcc_customer
                        WHERE C_W_ID = ? AND C_D_ID = ? AND C_ID = ?""")
                .param(1, w_id)
                .param(2, d_id)
                .param(3, c_id)
                .query()
                .singleRow();
    }
}
