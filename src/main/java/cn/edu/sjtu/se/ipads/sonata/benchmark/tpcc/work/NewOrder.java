package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exceptions.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Tables;
import org.apache.commons.lang3.tuple.Pair;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class NewOrder {
    public record StockUpdate(int s_quantity, int ol_quantity, int s_remote_cnt_increment, int ol_i_id,
                              int ol_supply_w_id) {
    }

    public record RemoteWork(int supplierWarehouseId, int orderWarehouseId, int orderDistrictId, Integer orderId,
                             List<RemoteItem> remoteItems) {
    }

    public record RemoteItem(int itemID, int orderQuantity, int orderLineNumber) {
    }

    private final Logger logger = LoggerFactory.getLogger(NewOrder.class);

    public final String getCustomer;
    public final String getWarehouse;
    public final String getDistrict;
    public final String insertNewOrder;
    public final String updateDistrict;
    public final String insertOrder;
    public final String getItem;
    public final String getStock;
    public final String updateStock;
    public final String insertOrderLine;

    private final JdbcClient jdbcClient;
    private final NamedParameterJdbcTemplate jdbcTemplate;

    public NewOrder(Tables tables, DataSource dataSource) {
        //language=GenericSQL
        this.getCustomer = "SELECT C_DISCOUNT, C_LAST, C_CREDIT FROM " + tables.customer() + " WHERE C_W_ID = ? AND C_D_ID = ? AND C_ID = ?";
        //language=GenericSQL
        this.getWarehouse = "SELECT W_TAX FROM " + tables.warehouse() + " WHERE W_ID = ?";
        //language=GenericSQL
        this.getDistrict = "SELECT D_NEXT_O_ID, D_TAX FROM " + tables.district() + " WHERE D_W_ID = ? AND D_ID = ? FOR UPDATE";
        //language=GenericSQL
        this.updateDistrict = """
                UPDATE %s
                   SET D_NEXT_O_ID = D_NEXT_O_ID + 1
                 WHERE D_W_ID = ? AND D_ID = ?""".formatted(tables.district());
        //language=GenericSQL
        this.insertOrder = """
                INSERT INTO %s (O_ID, O_D_ID, O_W_ID, O_C_ID, O_ENTRY_D, O_OL_CNT, O_ALL_LOCAL)
                VALUES (?, ?, ?, ?, ?, ?, ?)""".formatted(tables.order());
        //language=GenericSQL
        this.insertNewOrder = "INSERT INTO " + tables.newOrder() + " (NO_O_ID, NO_D_ID, NO_W_ID) VALUES ( ?, ?, ?)";
        //language=GenericSQL
        this.getItem = "SELECT I_PRICE, I_NAME , I_DATA FROM " + tables.item() + " WHERE I_ID = ?";
        //language=GenericSQL
        this.getStock = """
                SELECT S_QUANTITY, S_DATA, S_DIST_01, S_DIST_02, S_DIST_03, S_DIST_04, S_DIST_05,
                       S_DIST_06, S_DIST_07, S_DIST_08, S_DIST_09, S_DIST_10
                  FROM %s
                 WHERE S_I_ID = ? AND S_W_ID = ? FOR UPDATE""".formatted(tables.stock());
        //language=GenericSQL
        this.insertOrderLine = """
                INSERT INTO %s (ol_w_id, ol_d_id, ol_o_id, ol_number, ol_i_id, ol_delivery_d, ol_amount, ol_supply_w_id, ol_quantity, ol_dist_info)
                VALUES (:ol_w_id, :ol_d_id, :ol_o_id, :ol_number, :ol_i_id, :ol_delivery_d, :ol_amount, :ol_supply_w_id, :ol_quantity, :ol_dist_info)""".formatted(
                tables.orderLine());
        //language=GenericSQL
        this.updateStock = """
                UPDATE %s
                   SET S_QUANTITY   = :s_quantity,
                       S_YTD        = S_YTD + :ol_quantity,
                       S_ORDER_CNT  = S_ORDER_CNT + 1,
                       S_REMOTE_CNT = S_REMOTE_CNT + :s_remote_cnt_increment
                 WHERE S_I_ID = :ol_i_id AND S_W_ID = :ol_supply_w_id""".formatted(tables.stock());

        this.jdbcClient = JdbcClient.create(dataSource);
        this.jdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
    }


    public Pair<List<OrderLine>, List<RemoteWork>> runPt1(Distribution dist) {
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

        var orderIdAndOrderLines = newOrderLocalPt1(dist.warehouseId(), districtID, customerID, numItems, allLocal,
                itemIDs, orderQuantities, orderLineNumbers);

        // Order id is only available after pt1
        List<RemoteWork> remoteWorks = new ArrayList<>();
        for (var entry : remoteItems.entrySet()) {
            remoteWorks.add(
                    new RemoteWork(entry.getKey(), dist.warehouseId(), districtID, orderIdAndOrderLines.getLeft(),
                            entry.getValue()));
        }

        return Pair.of(orderIdAndOrderLines.getRight(), remoteWorks);
    }

    // Pt1 processes the local order line item and return order id & line item info for pt2 to do insert
    private Pair<Integer, List<OrderLine>> newOrderLocalPt1(int w_id, int d_id, int c_id, int o_ol_cnt, int o_all_local,
                                                            List<Integer> itemIDs, List<Integer> orderQuantities,
                                                            List<Integer> orderLineNumbers) {
        getCustomer(w_id, d_id, c_id);
        getWarehouse(w_id);
        int d_next_o_id = getDistrict(w_id, d_id);
        updateDistrict(w_id, d_id);
        insertOrder(w_id, d_id, c_id, o_ol_cnt, o_all_local, d_next_o_id);
        insertNewOrder(w_id, d_id, d_next_o_id);

        var orderLines = new ArrayList<OrderLine>();
        var stockUpdates = new ArrayList<StockUpdate>();

        for (int i = 0; i < itemIDs.size(); i++) {
            int ol_i_id = itemIDs.get(i);
            int ol_quantity = orderQuantities.get(i);
            int ol_number = orderLineNumbers.get(i);

            // this may occasionally error and that's ok!
            int s_quantity = getStockQuantityAndMakeOrderLine(w_id, d_id, d_next_o_id, w_id, orderLines, ol_i_id,
                    ol_quantity, ol_number);
            stockUpdates.add(new StockUpdate(s_quantity, ol_quantity, 0, ol_i_id, w_id));
        }

        //language=GenericSQL
        jdbcTemplate.batchUpdate(updateStock, SqlParameterSourceUtils.createBatch(stockUpdates));

        return Pair.of(d_next_o_id, orderLines);
    }

    // Pt2 inserts order line rows, with district info potentially retrieved from remote stock
    public void newOrderLocalPt2(List<OrderLine> orderLines) {
        //language=GenericSQL
        jdbcTemplate.batchUpdate(insertOrderLine, SqlParameterSourceUtils.createBatch(orderLines));
    }

    // Remote retrieve and update the stock info of remote items
    public List<OrderLine> newOrderRemote(RemoteWork remoteWork) {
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
            int s_quantity = getStockQuantityAndMakeOrderLine(w_id, d_id, o_id, ol_supply_w_id, orderLines, ol_i_id,
                    ol_quantity, ol_number);
            stockUpdates.add(new StockUpdate(s_quantity, ol_quantity, 1, ol_i_id, w_id));
        }

        //language=GenericSQL
        jdbcTemplate.batchUpdate(updateStock, SqlParameterSourceUtils.createBatch(stockUpdates));

        return orderLines;
    }

    private int getStockQuantityAndMakeOrderLine(int w_id, int d_id, int o_id, int ol_supply_w_id,
                                                 ArrayList<OrderLine> orderLines, int ol_i_id, int ol_quantity,
                                                 int ol_number) {
        float i_price = getItemPrice(ol_i_id);
        float ol_amount = ol_quantity * i_price;

        Map<String, Object> s = getStock(ol_supply_w_id, ol_i_id);
        int s_quantity = (int) s.get("S_QUANTITY");
        if (s_quantity - ol_quantity >= 10) {
            s_quantity -= ol_quantity;
        } else {
            s_quantity += -ol_quantity + 91;
        }

        String ol_dist_info = getDistInfo(d_id, s);

        orderLines.add(new OrderLine(w_id, d_id, o_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, null, ol_amount,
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
        //language=GenericSQL
        return jdbcClient.sql(getStock).param(1, ol_i_id).param(2, ol_supply_w_id).query().singleRow();
    }

    private float getItemPrice(int ol_i_id) {
        try {
            var row = jdbcClient.sql(getItem).param(1, ol_i_id).query().singleRow();
            return ((BigDecimal) row.get("I_PRICE")).floatValue();
        } catch (IncorrectResultSizeDataAccessException e) {
            throw new ItemNotFoundException(ol_i_id, e);
        }
    }

    private void insertNewOrder(int w_id, int d_id, int o_id) {
        int result = jdbcClient.sql(insertNewOrder).param(1, o_id).param(2, d_id).param(3, w_id).update();
        if (result == 0) {
            logger.warn("new order not inserted");
        }
    }

    private void insertOrder(int w_id, int d_id, int c_id, int o_ol_cnt, int o_all_local, int o_id) {
        //language=GenericSQL
        int result = jdbcClient.sql(insertOrder)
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

    private void updateDistrict(int w_id, int d_id) {
        int result = jdbcClient.sql(updateDistrict).param(1, w_id).param(2, d_id).update();
        if (result == 0) {
            throw new RuntimeException(
                    "Error!! Cannot update next_order_id on district for D_ID=" + d_id + " D_W_ID=" + w_id);
        }
    }

    private int getDistrict(int w_id, int d_id) {
        var row = jdbcClient.sql(getDistrict).param(1, w_id).param(2, d_id).query().singleRow();
        return (int) row.get("D_NEXT_O_ID");
    }

    private void getWarehouse(int w_id) {
        jdbcClient.sql(getWarehouse).param(1, w_id).query().singleValue();
    }

    private void getCustomer(int w_id, int d_id, int c_id) {
        jdbcClient.sql(getCustomer).param(1, w_id).param(2, d_id).param(3, c_id).query().singleRow();
    }
}
