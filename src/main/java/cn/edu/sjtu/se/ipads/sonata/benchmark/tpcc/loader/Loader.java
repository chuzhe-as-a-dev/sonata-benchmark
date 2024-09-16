package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.*;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.ddl.Ddl;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml.Dml;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml.EpoxyDml;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml.OrdinaryDml;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.ThreadLocalRandom;

public abstract class Loader {
    protected final JdbcClient jdbcClient;
    protected final NamedParameterJdbcTemplate jdbcTemplate;
    protected final Tables tables;
    protected final Ddl ddl;
    private final Dml dml;

    public Loader(DataSource DataSource, Tables tables, Ddl ddl, boolean epoxy) {
        this.jdbcClient = JdbcClient.create(DataSource);
        this.jdbcTemplate = new NamedParameterJdbcTemplate(DataSource);
        this.ddl = ddl;
        this.tables = tables;
        this.dml = epoxy ? new EpoxyDml(tables) : new OrdinaryDml(this.tables);
    }

    final public void clearTables(int whCount) {
        for (int wId = 1; wId <= whCount; wId++) {
            jdbcClient.sql(dml.clearTable(tables.warehouse(), wId)).update();
            jdbcClient.sql(dml.clearTable(tables.item(), wId)).update();
            jdbcClient.sql(dml.clearTable(tables.stock(), wId)).update();
            jdbcClient.sql(dml.clearTable(tables.district(), wId)).update();
            jdbcClient.sql(dml.clearTable(tables.customer(), wId)).update();
            jdbcClient.sql(dml.clearTable(tables.history(), wId)).update();
            jdbcClient.sql(dml.clearTable(tables.order(), wId)).update();
            jdbcClient.sql(dml.clearTable(tables.newOrder(), wId)).update();
            jdbcClient.sql(dml.clearTable(tables.orderLine(), wId)).update();
        }
    }

    final public void init(int whCount, boolean clearHistories) throws Exception {
        preInit();

        for (int wId = 1; wId <= whCount; wId++) {
            ddl.warehouse(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.item(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.stock(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.district(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.customer(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.history(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.order(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.newOrder(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.orderLine(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
        }

        initItems(whCount);
        initWarehouses(whCount);
        initStocks(whCount);
        initDistricts(whCount, clearHistories);
        initCustomers(whCount);
        if (clearHistories) {
            initHistories(whCount);
        }
        initOrders(whCount, clearHistories);
        initNewOrders(whCount, clearHistories);
        initOrderLines(whCount, clearHistories);

        // GC here because many small objects are created, especially at 1st init or when wh count increases.
        System.gc();
    }

    protected void preInit() {
    }

    final protected void initItems(int whCount) throws Exception {
        // The item details are not exactly the same across databases. They have the same IDs though, so txn
        // behavior-wise it's not distinguishable, so we are not "fixing" it.

        int wId = 1;
        loadForWarehouse(tables.item(), wId, "i_id", Constants.ITEM_COUNT, () -> {
            var items = new ArrayList<Item>();
            for (int i_id = 1; i_id <= Constants.ITEM_COUNT; i_id++) {
                items.add(Item.makeOne(i_id));
            }
            jdbcTemplate.batchUpdate(dml.insertWarehouseOneItems(), SqlParameterSourceUtils.createBatch(items));
            return null;
        });

        for (wId = 2; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.item(), wId, "i_id", Constants.ITEM_COUNT, () -> {
                jdbcClient.sql(dml.insertOtherWarehouseItems(finalWId)).update();
                return null;
            });
        }
    }

    final protected void initWarehouses(int whCount) throws Exception {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.warehouse(), wId, "w_id", 1, () -> {
                jdbcClient.sql(dml.insertWarehouses(finalWId)).paramSource(Warehouse.makeOne(finalWId)).update();
                return null;
            });
        }
    }

    final protected void initStocks(int whCount) throws Exception {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.stock(), wId, "s_w_id, s_i_id", Constants.ITEM_COUNT, () -> {
                var stocks = new ArrayList<Stock>(); // 100k inserts per batch
                for (int s_i_id = 1; s_i_id <= Constants.ITEM_COUNT; s_i_id++) {
                    stocks.add(Stock.makeOne(s_i_id, finalWId));
                }
                jdbcTemplate.batchUpdate(dml.insertStocks(finalWId), SqlParameterSourceUtils.createBatch(stocks));
                return null;
            });
        }
    }

    final protected void initDistricts(int whCount, boolean clearHistories) throws Exception {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.district(), wId, "d_w_id, d_id", Constants.DIST_PER_WH, () -> {
                var districts = new ArrayList<District>();
                for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                    districts.add(District.makeOne(d_id, finalWId));
                }
                jdbcTemplate.batchUpdate(dml.insertDistricts(finalWId), SqlParameterSourceUtils.createBatch(districts));
                return null;
            });

            if (clearHistories) {
                jdbcClient.sql(dml.resetDistrictOrderId(wId))
                        .param("d_next_o_id", Constants.CUST_PER_DIST + 1)
                        .update();
            }
        }
    }

    final protected void initCustomers(int whCount) throws Exception {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.customer(), wId, "c_w_id, c_d_id, c_id",
                    Constants.DIST_PER_WH * Constants.CUST_PER_DIST, () -> {
                        var customers = new ArrayList<Customer>(); // 30k inserts per batch
                        for (int c_d_id = 1; c_d_id <= Constants.DIST_PER_WH; c_d_id++) {
                            for (int c_id = 1; c_id <= Constants.CUST_PER_DIST; c_id++) {
                                customers.add(Customer.makeOne(c_id, c_d_id, finalWId));
                            }
                        }
                        jdbcTemplate.batchUpdate(dml.insertCustomers(finalWId),
                                SqlParameterSourceUtils.createBatch(customers));
                        return null;
                    });
        }
    }

    final protected void initHistories(int whCount) throws Exception {
        for (int wId = 1; wId <= whCount; wId++) {
            // for each customer, keep only 1 earliest history entry
            jdbcClient.sql(dml.deleteExcessiveHistories(wId)).param("home_w_id", wId).update();

            int finalWId = wId;
            loadForWarehouse(tables.history(), wId, "h_c_id, h_c_d_id, h_c_w_id, h_date",
                    Constants.DIST_PER_WH * Constants.CUST_PER_DIST, () -> {
                        var histories = new ArrayList<History>(); // 30k inserts per batch
                        for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                            for (int c_id = 1; c_id <= Constants.CUST_PER_DIST; c_id++) {
                                histories.add(History.makeOne(c_id, d_id, finalWId));
                            }
                        }
                        jdbcTemplate.batchUpdate(dml.insertHistories(finalWId),
                                SqlParameterSourceUtils.createBatch(histories));
                        return null;
                    });
        }
    }

    final protected void initOrders(int whCount, boolean clearHistories) throws Exception {
        for (int wId = 1; wId <= whCount; wId++) {
            // Remove orders added during benchmarking
            if (clearHistories) {
                jdbcClient.sql(dml.deleteBenchmarkTimeOrders(wId))
                        .param("max_init_oid", Constants.CUST_PER_DIST)
                        .update();
            }

            int finalWId = wId;
            loadForWarehouse(tables.order(), wId, "o_w_id, o_d_id, o_id",
                    Constants.DIST_PER_WH * Constants.CUST_PER_DIST, clearHistories, clearHistories, () -> {
                        var orders = new ArrayList<Order>();  // 30k inserts per batch

                        for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                            // TPC-C 4.3.3.1: o_c_id must be a permutation of [1, 3000]
                            int[] c_ids = new int[Constants.CUST_PER_DIST];
                            for (int i = 0; i < Constants.CUST_PER_DIST; ++i) {
                                c_ids[i] = i + 1;
                            }

                            // Collections.shuffle exists, but there is no
                            // Arrays.shuffle
                            for (int i = 0; i < c_ids.length - 1; ++i) {
                                int remaining = c_ids.length - i - 1;
                                int swapIndex = ThreadLocalRandom.current().nextInt(remaining) + i + 1;

                                int temp = c_ids[swapIndex];
                                c_ids[swapIndex] = c_ids[i];
                                c_ids[i] = temp;
                            }

                            for (int o_id = 1; o_id <= Constants.CUST_PER_DIST; o_id++) {
                                orders.add(Order.makeOne(o_id, d_id, finalWId, c_ids[o_id - 1]));
                            }
                        }

                        jdbcTemplate.batchUpdate(dml.insertOrders(finalWId),
                                SqlParameterSourceUtils.createBatch(orders));
                        return null;
                    });
        }
    }

    final protected void initNewOrders(int whCount, boolean clearHistories) throws Exception {
        for (int wId = 1; wId <= whCount; wId++) {
            // Remove orders added during benchmarking
            if (clearHistories) {
                jdbcClient.sql(dml.deleteAllNewOrders(wId)).update();
            }

            int finalWId = wId;
            loadForWarehouse(tables.newOrder(), wId, "no_w_id, no_d_id, no_o_id",
                    Constants.DIST_PER_WH * (Constants.CUST_PER_DIST - Constants.FIRST_UNPROCESSED_O_ID + 1),
                    clearHistories, clearHistories, () -> {
                        var newOrders = new ArrayList<NewOrder>();  // 9k inserts per batch
                        for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                            for (int o_id = 1; o_id <= Constants.CUST_PER_DIST; o_id++) {
                                // 900 rows in the NEW-ORDER table corresponding to the last
                                // 900 rows in the ORDER table for that district (i.e.,
                                // with NO_O_ID between 2,101 and 3,000)
                                if (o_id >= Constants.FIRST_UNPROCESSED_O_ID) {
                                    newOrders.add(NewOrder.makeOne(o_id, d_id, finalWId));
                                }
                            }
                        }
                        jdbcTemplate.batchUpdate(dml.insertNewOrders(finalWId),
                                SqlParameterSourceUtils.createBatch(newOrders));
                        return null;
                    });
        }
    }

    final protected void initOrderLines(int whCount, boolean clearHistories) throws Exception {
        for (int wId = 1; wId <= whCount; wId++) {
            if (clearHistories) {
                jdbcClient.sql(dml.deleteBenchmarkTimeOrderLines(wId))
                        .param("max_init_oid", Constants.CUST_PER_DIST)
                        .update();
            }

            int finalWId = wId;
            loadForWarehouse(tables.orderLine(), wId, "ol_w_id, ol_d_id, ol_o_id, ol_number",
                    Constants.DIST_PER_WH * Constants.CUST_PER_DIST * 5,
                    Constants.DIST_PER_WH * Constants.CUST_PER_DIST * 15, clearHistories, clearHistories, () -> {
                        for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                            var rows = jdbcClient.sql(dml.getOrderLineItemCounts(finalWId))
                                    .param("w", finalWId)
                                    .param("d", d_id)
                                    .query()
                                    .listOfRows();

                            var orderLines = new ArrayList<OrderLine>();  // approximately 30k inserts per batch
                            for (var row : rows) {
                                int o_id = (int) row.get("o_id");
                                int ol_cnt = (int) row.get("o_ol_cnt");
                                for (int l = 1; l <= ol_cnt; l++) {
                                    orderLines.add(OrderLine.makeOne(o_id, d_id, finalWId, l));
                                }
                            }

                            jdbcTemplate.batchUpdate(dml.insertOrderLines(finalWId),
                                    SqlParameterSourceUtils.createBatch(orderLines));
                        }
                        return null;
                    });

            boolean consistent = jdbcClient.sql(dml.checkOrderLineItemCounts(wId)).query(Boolean.class).single();
            if (!consistent) {
                throw new RuntimeException(
                        "Order line item counts are inconsistent between order and order line table.");
            }
        }
    }

    private void loadForWarehouse(String tablePrefix, int wId, String pk, int ultimateSize,
            Callable<Void> loader) throws Exception {
        loadForWarehouse(tablePrefix, wId, pk, ultimateSize, true, true, loader);
    }

    private void loadForWarehouse(String tablePrefix, int wId, String pk, int ultimateSize,
            boolean nullOrUltimateSizeBeforeInit, boolean ultimateSizeAfterInit,
            Callable<Void> loader) throws Exception {
        int existingSize = jdbcClient.sql(dml.countTable(tablePrefix, wId, pk)).query(Integer.class).single();
        if (existingSize == 0) {
            loader.call();
        } else if (nullOrUltimateSizeBeforeInit && existingSize != ultimateSize) {
            throw new RuntimeException("Unexpected number of %s (wh=%d) rows before init".formatted(tablePrefix, wId));
        }

        if (ultimateSizeAfterInit) {
            checkTableRowCount(tablePrefix, wId, pk, ultimateSize);
        }
    }

    private void loadForWarehouse(String tablePrefix, int wId, String pk, int ultimateSizeLow, int ultimateSizeHigh,
            boolean nullOrUltimateSizeBeforeInit, boolean ultimateSizeAfterInit,
            Callable<Void> loader) throws Exception {
        int existingSize = jdbcClient.sql(dml.countTable(tablePrefix, wId, pk)).query(Integer.class).single();
        if (existingSize == 0) {
            loader.call();
        } else if (nullOrUltimateSizeBeforeInit &&
                   (existingSize < ultimateSizeLow || existingSize > ultimateSizeHigh)) {
            throw new RuntimeException("Unexpected number of %s_%d rows before init".formatted(tablePrefix, wId));
        }

        if (ultimateSizeAfterInit) {
            checkTableRowCount(tablePrefix, wId, pk, ultimateSizeLow, ultimateSizeHigh);
        }
    }

    private void checkTableRowCount(String tablePrefix, int wId, String pk, int expected) {
        int size = jdbcClient.sql(dml.countTable(tablePrefix, wId, pk)).query(Integer.class).single();
        if (size != expected) {
            throw new RuntimeException(
                    "Incorrect number of final rows in %s (wh=%d) table.".formatted(tablePrefix, wId));
        }
    }

    private void checkTableRowCount(String tablePrefix, int wId, String pk, int expectedLow, int expectedHigh) {
        int size = jdbcClient.sql(dml.countTable(tablePrefix, wId, pk)).query(Integer.class).single();
        if (size < expectedLow || size > expectedHigh) {
            throw new RuntimeException(
                    "Incorrect number of final rows in %s (wh=%d) table.".formatted(tablePrefix, wId));
        }
    }
}
