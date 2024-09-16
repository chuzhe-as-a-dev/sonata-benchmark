package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.District;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Stock;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.exception.EpoxySnapshotIsolationAnomalyException;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.IncorrectResultSizeDataAccessException;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder.Item;
import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder.RemoteWork;
import static cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext.repeatUntilSuccess;

@Slf4j
public class EpoxyNewOrder extends EpoxyTransaction {

    public static class Context {
        public final int warehouseId;
        public final int districtId;
        public final int customerId;
        public final int numItems;
        public final int allLocal;
        public final List<Integer> itemIds;
        public final List<Integer> orderQuantities;
        public final List<Integer> orderLineNumbers;
        public final Map<Integer, List<Item>> remoteItems;
        public final List<OrderLine> orderLines = new ArrayList<>();

        Context(int warehouseId, int districtId, int customerId, int numItems, int allLocal, List<Integer> itemIds,
                List<Integer> orderQuantities, List<Integer> orderLineNumbers, Map<Integer, List<Item>> remoteItems) {
            this.warehouseId = warehouseId;
            this.districtId = districtId;
            this.customerId = customerId;
            this.numItems = numItems;
            this.allLocal = allLocal;
            this.itemIds = itemIds;
            this.orderQuantities = orderQuantities;
            this.orderLineNumbers = orderLineNumbers;
            this.remoteItems = remoteItems;
        }
    }

    //language=GenericSQL
    public final String getCustomer = """
            select c_discount, c_last, c_credit
              from %s_epoxy_%%d
             where c_w_id = ?
               and c_d_id = ?
               and c_id = ?""".formatted(tables.customer());

    //language=GenericSQL
    public final String getWarehouse = """
            select w_tax
              from %s_epoxy_%%d
             where w_id = ?""".formatted(tables.warehouse());

    //language=GenericSQL
    public final String getDistrict = """
            select *
              from %s_epoxy_%%d
             where d_w_id = ?
               and d_id = ?""".formatted(tables.district());

    //language=GenericSQL
    public final String getItem = """
            select i_price, i_name , i_data
              from %s_epoxy_%%d
             where i_id = ?""".formatted(tables.item());

    //language=GenericSQL
    public final String getStock = """
            select *
              from %s_epoxy_%%d
             where s_i_id = ?
               and s_w_id = ?""".formatted(tables.stock());


    public EpoxyNewOrder(Tables tables, DataSource dataSource, DbType dbType) {
        super(tables, dataSource, dbType);
    }

    public Context makeContext(int warehouseId, int numWarehouses, int remoteItemChance) {
        int districtId = Routines.randomNumber(1, Constants.DIST_PER_WH);
        int customerId = Routines.getCustomerId();

        int numItems = Routines.randomNumber(5, 15);
        int allLocal = 1;

        List<Integer> itemIds = new ArrayList<>(numItems);
        List<Integer> orderQuantities = new ArrayList<>(numItems);
        List<Integer> orderLineNumbers = new ArrayList<>(numItems);
        Map<Integer, List<Item>> remoteItems = new HashMap<>();  // supply_w_id -> details

        for (int orderLineNumber = 1; orderLineNumber <= numItems; orderLineNumber++) {
            int itemId = Routines.getItemId();
            int orderQuantity = Routines.randomNumber(1, 10);

            // we need to cause 1% of the new orders to be rolled back.
            if (orderLineNumber == numItems) {
                if (Routines.randomNumber(1, 100) == 1) {
                    itemId = Constants.INVALID_ITEM_ID;
                }
            }

            if (numWarehouses > 1 && Routines.randomNumber(1, 100) <= remoteItemChance) {
                int supplierWarehouseId;
                do {
                    supplierWarehouseId = Routines.randomNumber(1, numWarehouses);
                } while (supplierWarehouseId == warehouseId);
                allLocal = 0;

                if (!remoteItems.containsKey(supplierWarehouseId)) {
                    remoteItems.put(supplierWarehouseId, new ArrayList<>());
                }
                remoteItems.get(supplierWarehouseId).add(new Item(itemId, orderQuantity, orderLineNumber));
            } else {
                itemIds.add(itemId);
                orderQuantities.add(orderQuantity);
                orderLineNumbers.add(orderLineNumber);
            }
        }

        return new Context(warehouseId, districtId, customerId, numItems, allLocal, itemIds, orderQuantities,
                orderLineNumbers, remoteItems);
    }

    public int prologue(SecondaryTxnContext secondaryTxnContext, Context context) throws Exception {
        var warehouseId = context.warehouseId;
        var districtId = context.districtId;
        var customerId = context.customerId;
        var numItems = context.numItems;
        var allLocal = context.allLocal;
        var itemIds = context.itemIds;
        var orderQuantities = context.orderQuantities;
        var orderLineNumbers = context.orderLineNumbers;
        var orderLines = context.orderLines;

        getCustomer(secondaryTxnContext, warehouseId, districtId, customerId);
        getWarehouse(secondaryTxnContext, warehouseId);

        var district = getDistrict(secondaryTxnContext, warehouseId, districtId);
        int d_next_o_id = district.d_next_o_id();

        updateDistrict(secondaryTxnContext, district);
        insertOrder(secondaryTxnContext, warehouseId, districtId, customerId, numItems, allLocal, d_next_o_id);
        insertNewOrder(secondaryTxnContext, warehouseId, districtId, d_next_o_id);

        // Handle local items
        for (int i = 0; i < itemIds.size(); i++) {
            int ol_i_id = itemIds.get(i);
            int ol_quantity = orderQuantities.get(i);
            int ol_number = orderLineNumbers.get(i);

            // this may occasionally error and that's ok!
            Stock newStock = getStockQuantityAndMakeOrderLine(secondaryTxnContext, warehouseId, districtId, d_next_o_id,
                    warehouseId, orderLines, ol_i_id, ol_quantity, ol_number);
            int result = secondaryTxnContext.upsert(dbType, tables.stock() + "_epoxy_" + newStock.s_w_id(),
                    newStock.s_w_id() + "|" + newStock.s_i_id(), newStock.s_w_id(), newStock.s_i_id(),
                    newStock.s_quantity(), newStock.s_ytd(), newStock.s_order_cnt(), newStock.s_remote_cnt(),
                    newStock.s_data(), newStock.s_dist_01(), newStock.s_dist_02(), newStock.s_dist_03(),
                    newStock.s_dist_04(), newStock.s_dist_05(), newStock.s_dist_06(), newStock.s_dist_07(),
                    newStock.s_dist_08(), newStock.s_dist_09(), newStock.s_dist_10());
            if (result == 0) {
                throw new EpoxySnapshotIsolationAnomalyException(
                        "A concurrent transaction has updated the same stock row and has already committed");
            }
        }

        return d_next_o_id;
    }

    public void epilogue(SecondaryTxnContext secondaryTxnContext, Context context,
            List<OrderLine> remoteOrderLines) throws Exception {
        var warehouseId = context.warehouseId;
        var orderLines = context.orderLines;

        orderLines.addAll(remoteOrderLines);
        for (OrderLine orderLine : orderLines) {
            int result = secondaryTxnContext.upsert(dbType, tables.orderLine() + "_epoxy_" + warehouseId,
                    orderLine.ol_w_id() + "|" + orderLine.ol_d_id() + "|" + orderLine.ol_o_id() + "|" +
                    orderLine.ol_number(), orderLine.ol_w_id(), orderLine.ol_d_id(), orderLine.ol_o_id(),
                    orderLine.ol_number(), orderLine.ol_i_id(), orderLine.ol_delivery_d(), orderLine.ol_amount(),
                    orderLine.ol_supply_w_id(), orderLine.ol_quantity(), orderLine.ol_dist_info());
            if (result == 1) {
                throw new RuntimeException(
                        "Order line already exists: w_id=%d, d_id=%d, o_id=%d, ol_num=%d".formatted(orderLine.ol_w_id(),
                                orderLine.ol_d_id(), orderLine.ol_o_id(), orderLine.ol_number()));
            }
        }
    }

    // Remote retrieve and update the stock info of remote items
    public List<OrderLine> handleRemoteItems(SecondaryTxnContext secondaryTxnContext,
            RemoteWork remoteWork) throws Exception {
        int ol_supply_w_id = remoteWork.supplierWarehouseId();
        int w_id = remoteWork.orderWarehouseId();
        int d_id = remoteWork.orderDistrictId();
        int o_id = remoteWork.orderId();
        List<Item> remoteItems = remoteWork.items();

        var orderLines = new ArrayList<OrderLine>();

        for (Item item : remoteItems) {
            int ol_i_id = item.itemId();
            int ol_quantity = item.orderQuantity();
            int ol_number = item.orderLineNumber();

            // this may occasionally error and that's ok!
            Stock newStock = getStockQuantityAndMakeOrderLine(secondaryTxnContext, w_id, d_id, o_id, ol_supply_w_id,
                    orderLines, ol_i_id, ol_quantity, ol_number);
            int result = secondaryTxnContext.upsert(dbType, tables.stock() + "_epoxy_" + newStock.s_w_id(),
                    newStock.s_w_id() + "|" + newStock.s_i_id(), newStock.s_w_id(), newStock.s_i_id(),
                    newStock.s_quantity(), newStock.s_ytd(), newStock.s_order_cnt(), newStock.s_remote_cnt(),
                    newStock.s_data(), newStock.s_dist_01(), newStock.s_dist_02(), newStock.s_dist_03(),
                    newStock.s_dist_04(), newStock.s_dist_05(), newStock.s_dist_06(), newStock.s_dist_07(),
                    newStock.s_dist_08(), newStock.s_dist_09(), newStock.s_dist_10());
            if (result == 0) {
                throw new EpoxySnapshotIsolationAnomalyException(
                        "A concurrent transaction has updated the same stock row and has already committed");
            }
        }

        return orderLines;
    }

    private Stock getStockQuantityAndMakeOrderLine(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id,
            int o_id, int ol_supply_w_id, List<OrderLine> orderLines, int ol_i_id, int ol_quantity,
            int ol_number) throws Exception {
        float i_price = getItemPrice(secondaryTxnContext, ol_supply_w_id, ol_i_id);
        float ol_amount = ol_quantity * i_price;

        Stock s = getStock(secondaryTxnContext, ol_supply_w_id, ol_i_id);
        int newQuantity = s.s_quantity();
        if (newQuantity - ol_quantity >= 10) {
            newQuantity -= ol_quantity;
        } else {
            newQuantity += -ol_quantity + 91;
        }

        String ol_dist_info = getDistInfo(secondaryTxnContext, d_id, s);

        orderLines.add(new OrderLine(o_id, d_id, w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, null, ol_amount,
                ol_dist_info));

        return new Stock(s.s_i_id(), s.s_w_id(), s.s_order_cnt(), s.s_remote_cnt(), newQuantity, s.s_ytd(), s.s_data(),
                s.s_dist_01(), s.s_dist_02(), s.s_dist_03(), s.s_dist_04(), s.s_dist_05(), s.s_dist_06(), s.s_dist_07(),
                s.s_dist_08(), s.s_dist_09(), s.s_dist_10());
    }

    private String getDistInfo(SecondaryTxnContext secondaryTxnContext, int d_id, Stock s) {
        return switch (d_id) {
            case 1 -> s.s_dist_01();
            case 2 -> s.s_dist_02();
            case 3 -> s.s_dist_03();
            case 4 -> s.s_dist_04();
            case 5 -> s.s_dist_05();
            case 6 -> s.s_dist_06();
            case 7 -> s.s_dist_07();
            case 8 -> s.s_dist_08();
            case 9 -> s.s_dist_09();
            case 10 -> s.s_dist_10();
            default -> null;
        };
    }

    private Stock getStock(SecondaryTxnContext secondaryTxnContext, int ol_supply_w_id, int ol_i_id) throws Exception {
        var stmt = getStock.formatted(ol_supply_w_id) + secondaryTxnContext.getFilterClause();
        return repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(ol_i_id)
                .param(ol_supply_w_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(Stock.class)
                .single());
    }

    private float getItemPrice(SecondaryTxnContext secondaryTxnContext, int read_from_w_id,
            int ol_i_id) throws Exception {
        try {
            var stmt = getItem.formatted(read_from_w_id) + secondaryTxnContext.getFilterClause();
            var row = repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                    .param(ol_i_id)
                    .params(secondaryTxnContext.getFilterParams())
                    .query()
                    .singleRow());
            return ((BigDecimal) row.get("i_price")).floatValue();
        } catch (IncorrectResultSizeDataAccessException e) {
            throw new ItemNotFoundException(ol_i_id, e);
        }
    }

    private void insertNewOrder(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id,
            int o_id) throws Exception {
        int result = secondaryTxnContext.upsert(dbType, tables.newOrder() + "_epoxy_" + w_id,
                w_id + "|" + d_id + "|" + o_id, w_id, d_id, o_id);
        if (result == 1) {
            throw new RuntimeException(
                    "New order row already exists: w_id=%d, d_id=%d, o_id=%d".formatted(w_id, d_id, o_id));
        }
    }

    private void insertOrder(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id, int c_id, int o_ol_cnt,
            int o_all_local, int o_id) throws Exception {
        int result = secondaryTxnContext.upsert(dbType, tables.order() + "_epoxy_" + w_id,
                w_id + "|" + d_id + "|" + o_id, w_id, d_id, o_id, c_id, null, o_ol_cnt, o_all_local,
                new Timestamp(System.currentTimeMillis()));
        if (result == 1) {
            throw new EpoxySnapshotIsolationAnomalyException(
                    "A concurrent transaction has inserted the same order row and has already committed");
        }
    }

    private void updateDistrict(SecondaryTxnContext secondaryTxnContext, District old) throws Exception {
        int w_id = old.d_w_id();
        int d_id = old.d_id();

        int result = secondaryTxnContext.upsert(dbType, tables.district() + "_epoxy_" + w_id, w_id + "|" + d_id,
                old.d_w_id(), old.d_id(), old.d_ytd(), old.d_tax(), old.d_next_o_id() + 1, old.d_name(),
                old.d_street_1(), old.d_street_2(), old.d_city(), old.d_state(), old.d_zip());
        if (result == 0) {
            throw new EpoxySnapshotIsolationAnomalyException(
                    "A concurrent transaction has updated the same district row and has already committed");
        }
    }

    private District getDistrict(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id) throws Exception {
        var stmt = getDistrict.formatted(w_id) + secondaryTxnContext.getFilterClause();
        return repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(w_id)
                .param(d_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(District.class)
                .single());
    }

    private void getWarehouse(SecondaryTxnContext secondaryTxnContext, int w_id) {
        String stmt = getWarehouse.formatted(w_id) + secondaryTxnContext.getFilterClause();
        repeatUntilSuccess(() -> {
            jdbcClient.sql(stmt).param(w_id).params(secondaryTxnContext.getFilterParams()).query().singleValue();
        });
    }

    private void getCustomer(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id, int c_id) {
        String stmt = getCustomer.formatted(w_id) + secondaryTxnContext.getFilterClause();
        repeatUntilSuccess(() -> {
            jdbcClient.sql(stmt)
                    .param(w_id)
                    .param(d_id)
                    .param(c_id)
                    .params(secondaryTxnContext.getFilterParams())
                    .query()
                    .singleRow();
        });
    }
}
