package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.*;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.Ddl;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.Dml;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.util.TimedRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;

public abstract class Loader extends TimedRunner {
    protected final JdbcClient jdbcClient;
    protected final NamedParameterJdbcTemplate jdbcTemplate;
    protected final Tables tables;
    protected final Ddl ddl;
    private final Dml dml;

    public Loader(DataSource DataSource, Tables tables, Ddl ddl) {
        this.jdbcClient = JdbcClient.create(DataSource);
        this.jdbcTemplate = new NamedParameterJdbcTemplate(DataSource);
        this.ddl = ddl;
        this.tables = tables;
        this.dml = new Dml(this.tables);
    }

    protected void preInit() {
    }

    final public void init(int whCount, boolean clearHistories) {
        preInit();

        for (int wId = 1; wId <= whCount; wId++) {
            jdbcClient.sql(ddl.warehouse(wId)).update();
            jdbcClient.sql(ddl.item(wId)).update();
            jdbcClient.sql(ddl.stock(wId)).update();
            jdbcClient.sql(ddl.district(wId)).update();
            jdbcClient.sql(ddl.customer(wId)).update();
            jdbcClient.sql(ddl.history(wId)).update();
            jdbcClient.sql(ddl.order(wId)).update();
            jdbcClient.sql(ddl.newOrder(wId)).update();
            jdbcClient.sql(ddl.orderLine(wId)).update();
            initCustomerIndex(wId);
        }

        initItems(whCount);
        initWarehouses(whCount);
        initStocks(whCount);
        initDistricts(whCount);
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

    protected abstract void initCustomerIndex(int wId);

    final protected void initItems(int whCount) {
        // Make sure every warehouse have the same set of items
        ThreadLocalRandom.current().setSeed(0);
        int wId = 1;
        loadForWarehouse(tables.item(), wId, Constants.ITEM_COUNT, () -> {
            var items = new ArrayList<Item>();
            for (int i_id = 1; i_id <= Constants.ITEM_COUNT; i_id++) {
                items.add(Item.makeOne(i_id));
            }
            jdbcTemplate.batchUpdate(dml.insertWarehouseOneItems(), SqlParameterSourceUtils.createBatch(items));
        });

        for (wId = 2; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.item(), wId, Constants.ITEM_COUNT,
                    () -> jdbcClient.sql(dml.insertOtherWarehouseItems(finalWId)).update());
        }

        // Ensure other tables are not correlated
        ThreadLocalRandom.current().setSeed(System.currentTimeMillis());
    }

    final protected void initWarehouses(int whCount) {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.warehouse(), wId, 1, () -> jdbcClient.sql(dml.insertWarehouses(finalWId))
                    .paramSource(Warehouse.makeOne(finalWId))
                    .update());
        }
    }

    final protected void initStocks(int whCount) {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.stock(), wId, Constants.ITEM_COUNT, () -> {
                var stocks = new ArrayList<Stock>(); // 100k inserts per batch
                for (int s_i_id = 1; s_i_id <= Constants.ITEM_COUNT; s_i_id++) {
                    stocks.add(Stock.makeOne(s_i_id, finalWId));
                }
                jdbcTemplate.batchUpdate(dml.insertStocks(finalWId), SqlParameterSourceUtils.createBatch(stocks));
            });
        }
    }

    final protected void initDistricts(int whCount) {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.district(), wId, Constants.DIST_PER_WH, () -> {
                var districts = new ArrayList<District>();
                for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                    districts.add(District.makeOne(d_id, finalWId));
                }
                jdbcTemplate.batchUpdate(dml.insertDistricts(finalWId),
                        SqlParameterSourceUtils.createBatch(districts));
            });
        }
    }

    final protected void initCustomers(int whCount) {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.customer(), wId, Constants.DIST_PER_WH * Constants.CUST_PER_DIST, () -> {
                var customers = new ArrayList<Customer>(); // 30k inserts per batch
                for (int c_d_id = 1; c_d_id <= Constants.DIST_PER_WH; c_d_id++) {
                    for (int c_id = 1; c_id <= Constants.CUST_PER_DIST; c_id++) {
                        customers.add(Customer.makeOne(c_id, c_d_id, finalWId));
                    }
                }
                jdbcTemplate.batchUpdate(dml.insertCustomers(finalWId),
                        SqlParameterSourceUtils.createBatch(customers));
            });
        }
    }

    final protected void initHistories(int whCount) {
        for (int wId = 1; wId <= whCount; wId++) {
            // for each customer, keep only 1 earliest history entry
            jdbcClient.sql(dml.deleteExcessiveHistories(wId)).param("home_w_id", wId).update();

            int finalWId = wId;
            loadForWarehouse(tables.history(), wId, Constants.DIST_PER_WH * Constants.CUST_PER_DIST, () -> {
                var histories = new ArrayList<History>(); // 30k inserts per batch
                for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                    for (int c_id = 1; c_id <= Constants.CUST_PER_DIST; c_id++) {
                        histories.add(new History(c_id, d_id, finalWId, d_id, finalWId,
                                new Timestamp(System.currentTimeMillis()), 10,
                                Routines.randomStr(Routines.randomNumber(10, 24))));
                    }
                }
                jdbcTemplate.batchUpdate(dml.insertHistories(finalWId),
                        SqlParameterSourceUtils.createBatch(histories));
            });
        }
    }

    final protected void initOrders(int whCount, boolean clearHistories) {
        for (int wId = 1; wId <= whCount; wId++) {
            // Remove orders added during benchmarking
            if (clearHistories) {
                jdbcClient.sql(dml.deleteBenchmarkTimeOrders(wId))
                        .param("max_init_oid", Constants.CUST_PER_DIST)
                        .update();
            }

            int finalWId = wId;
            loadForWarehouse(tables.order(), wId, Constants.DIST_PER_WH * Constants.CUST_PER_DIST, clearHistories,
                    clearHistories, () -> {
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
                    });
        }
    }

    final protected void initNewOrders(int whCount, boolean clearHistories) {
        for (int wId = 1; wId <= whCount; wId++) {
            // Remove orders added during benchmarking
            if (clearHistories) {
                jdbcClient.sql(dml.deleteAllNewOrders(wId)).update();
            }

            int finalWId = wId;
            loadForWarehouse(tables.newOrder(), wId,
                    Constants.DIST_PER_WH * (Constants.CUST_PER_DIST - Constants.FIRST_UNPROCESSED_O_ID + 1),
                    clearHistories, clearHistories, () -> {
                        var newOrders = new ArrayList<NewOrder>();  // 9k inserts per batch
                        for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                            for (int o_id = 1; o_id <= Constants.CUST_PER_DIST; o_id++) {
                                // 900 rows in the NEW-ORDER table corresponding to the last
                                // 900 rows in the ORDER table for that district (i.e.,
                                // with NO_O_ID between 2,101 and 3,000)
                                if (o_id >= Constants.FIRST_UNPROCESSED_O_ID) {
                                    newOrders.add(new NewOrder(o_id, d_id, finalWId));
                                }
                            }
                        }
                        jdbcTemplate.batchUpdate(dml.insertNewOrders(finalWId),
                                SqlParameterSourceUtils.createBatch(newOrders));
                    });
        }
    }

    final protected void initOrderLines(int whCount, boolean clearHistories) {
        for (int wId = 1; wId <= whCount; wId++) {
            if (clearHistories) {
                jdbcClient.sql(dml.deleteBenchmarkTimeOrderLines(wId))
                        .param("max_init_oid", Constants.CUST_PER_DIST)
                        .update();
            }

            int finalWId = wId;
            loadForWarehouse(tables.orderLine(), wId, Constants.DIST_PER_WH * Constants.CUST_PER_DIST * 5,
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
                    });

            boolean consistent = jdbcClient.sql(dml.checkOrderLineItemCounts(wId)).query(Boolean.class).single();
            if (!consistent) {
                throw new RuntimeException(
                        "Order line item counts are inconsistent between order and order line table.");
            }
        }
    }

    private void loadForWarehouse(String tablePrefix, int wId, int ultimateSize, Runnable loader) {
        loadForWarehouse(tablePrefix, wId, ultimateSize, true, true, loader);
    }

    private void loadForWarehouse(String tablePrefix, int wId, int ultimateSize, boolean nullOrUltimateSizeBeforeInit,
                                  boolean ultimateSizeAfterInit, Runnable loader) {
        int existingSize = jdbcClient.sql(dml.countTable(tablePrefix, wId)).query(Integer.class).single();
        if (existingSize == 0) {
            try {
                loader.run();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        } else if (nullOrUltimateSizeBeforeInit && existingSize != ultimateSize) {
            throw new RuntimeException("Unexpected number of %s_%d rows before init".formatted(tablePrefix, wId));
        }

        if (ultimateSizeAfterInit) {
            checkTableRowCount(tablePrefix, wId, ultimateSize);
        }
    }

    private void loadForWarehouse(String tablePrefix, int wId, int ultimateSizeLow, int ultimateSizeHigh,
                                  boolean nullOrUltimateSizeBeforeInit, boolean ultimateSizeAfterInit,
                                  Runnable loader) {
        int existingSize = jdbcClient.sql(dml.countTable(tablePrefix, wId)).query(Integer.class).single();
        if (existingSize == 0) {
            try {
                loader.run();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        } else if (nullOrUltimateSizeBeforeInit && (existingSize < ultimateSizeLow || existingSize > ultimateSizeHigh)) {
            throw new RuntimeException("Unexpected number of %s_%d rows before init".formatted(tablePrefix, wId));
        }

        if (ultimateSizeAfterInit) {
            checkTableRowCount(tablePrefix, wId, ultimateSizeLow, ultimateSizeHigh);
        }
    }

    private void checkTableRowCount(String tablePrefix, int wId, int expected) {
        checkTableRowCount(tablePrefix + "_" + wId, expected);
    }

    private void checkTableRowCount(String table, int expected) {
        boolean asExpected = jdbcClient.sql("select count(*) = :expected from " + table)
                .param("expected", expected)
                .query(Boolean.class)
                .single();
        if (!asExpected) {
            throw new RuntimeException("Incorrect number of final rows in " + table + " table.");
        }
    }

    private void checkTableRowCount(String tablePrefix, int wId, int expectedLow, int expectedHigh) {
        boolean asExpected = jdbcClient.sql(
                        "select count(*) >= :low and count(*) <= :high from " + tablePrefix + "_" + wId)
                .param("low", expectedLow)
                .param("high", expectedHigh)
                .query(Boolean.class)
                .single();
        if (!asExpected) {
            throw new RuntimeException("Incorrect number of final rows in " + tablePrefix + " table.");
        }
    }
}
