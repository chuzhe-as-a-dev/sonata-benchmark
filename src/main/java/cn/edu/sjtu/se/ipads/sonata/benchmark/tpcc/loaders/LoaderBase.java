package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.*;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Tables;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;

public abstract class LoaderBase {
    private static final Logger log = LoggerFactory.getLogger(LoaderBase.class);
    protected final JdbcClient jdbcClient;
    protected final NamedParameterJdbcTemplate jdbcTemplate;
    protected final Tables tables;
    protected final Ddls ddls;
    private final Stmts stmts;

    public LoaderBase(DataSource DataSource, Tables tables, Ddls ddls) {
        this.jdbcClient = JdbcClient.create(DataSource);
        this.jdbcTemplate = new NamedParameterJdbcTemplate(DataSource);
        this.ddls = ddls;
        this.tables = tables;
        this.stmts = new Stmts(this.tables);
    }

    protected void preInit() {
    }

    final public void init(int whCount, boolean clearHistories) {
        preInit();

        jdbcClient.sql(ddls.warehouse()).update();
        jdbcClient.sql(ddls.item()).update();
        jdbcClient.sql(ddls.stock()).update();
        jdbcClient.sql(ddls.district()).update();
        jdbcClient.sql(ddls.customer()).update();
        jdbcClient.sql(ddls.history()).update();
        jdbcClient.sql(ddls.order()).update();
        jdbcClient.sql(ddls.newOrder()).update();
        jdbcClient.sql(ddls.orderLine()).update();

        initCustomerIndex();

        Logger logger = LoggerFactory.getLogger(getClass());

        long start = System.currentTimeMillis();
        long end;

        timeIt(this::initItems, "item table initialization");
        timeIt(() -> {
            initWarehouses(whCount);
        }, "warehouse table initialization");
        timeIt(() -> {
            initStocks(whCount);
        }, "stock table initialization");
        timeIt(() -> {
            initDistricts(whCount);
        }, "district table initialization");
        timeIt(() -> {
            initCustomers(whCount);
        }, "customer table initialization");
        if (clearHistories) {
            timeIt(() -> {
                initHistories(whCount);
            }, "history table initialization");
        }
        timeIt(() -> {
            initOrders(whCount, clearHistories);
        }, "order table initialization");
        timeIt(() -> {
            initNewOrders(whCount, clearHistories);
        }, "new order table initialization");
        timeIt(() -> {
            initOrderLines(whCount, clearHistories);
        }, "order line table initialization");

        // GC here because many small objects are created, especially at 1st init or when wh count increases.
        System.gc();
    }

    protected abstract void initCustomerIndex();

    protected abstract String deleteExcessiveHistoriesStmt();

    final protected void initItems() {
        int existingSize = jdbcClient.sql(stmts.countItems).query(Integer.class).single();
        if (existingSize == Constants.ITEM_COUNT) {
            return;
        }

        // It's impossible to have a different size, by TPC-C, so we repopulate from scratch
        jdbcClient.sql(stmts.deleteAllItems).update();

        var items = new ArrayList<Item>();
        for (int i_id = 1; i_id <= Constants.ITEM_COUNT; i_id++) {
            items.add(Item.makeOne(i_id));
        }
        jdbcTemplate.batchUpdate(stmts.insertItems, SqlParameterSourceUtils.createBatch(items));
    }

    final protected void initWarehouses(int whCount) {
        int existingSize = jdbcClient.sql(stmts.countWarehouses).query(Integer.class).single();
        if (existingSize > whCount) {
            jdbcClient.sql(stmts.deleteExcessiveWarehouses).param("wh", whCount).update();
        } else {
            var warehouses = new ArrayList<Warehouse>();
            for (int w_id = existingSize + 1; w_id <= whCount; w_id++) {
                warehouses.add(Warehouse.makeOne(w_id));
            }
            jdbcTemplate.batchUpdate(stmts.insertWarehouses, SqlParameterSourceUtils.createBatch(warehouses));
        }

        checkTableRowCount(tables.warehouse(), whCount);
    }

    final protected void initStocks(int whCount) {
        int existingWh = jdbcClient.sql(stmts.countStockWarehouses).query(Integer.class).single();
        if (existingWh > whCount) {
            jdbcClient.sql(stmts.deleteExcessiveStocks).param("w", whCount).update();
        } else {
            for (int s_w_id = existingWh + 1; s_w_id <= whCount; s_w_id++) {
                var stocks = new ArrayList<Stock>(); // 100k inserts per batch
                for (int s_i_id = 1; s_i_id <= Constants.ITEM_COUNT; s_i_id++) {
                    stocks.add(Stock.makeOne(s_i_id, s_w_id));
                }
                jdbcTemplate.batchUpdate(stmts.insertStocks, SqlParameterSourceUtils.createBatch(stocks));
            }
        }

        checkTableRowCount(tables.stock(), whCount * Constants.ITEM_COUNT);
    }

    final protected void initDistricts(int whCount) {
        int existingWh = jdbcClient.sql(stmts.countDistrictWarehouses).query(Integer.class).single();
        if (existingWh > whCount) {
            jdbcClient.sql(stmts.deleteExcessiveDistricts).param("w", whCount).update();
        } else {
            var districts = new ArrayList<District>();
            for (int d_w_id = existingWh + 1; d_w_id <= whCount; d_w_id++) {
                for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                    districts.add(District.makeOne(d_id, d_w_id));
                }
            }
            jdbcTemplate.batchUpdate(stmts.insertDistricts, SqlParameterSourceUtils.createBatch(districts));
        }

        checkTableRowCount(tables.district(), whCount * Constants.DIST_PER_WH);
    }

    final protected void initCustomers(int whCount) {
        int existingWh = jdbcClient.sql(stmts.countCustomerWarehouses).query(Integer.class).single();
        if (existingWh > whCount) {
            jdbcClient.sql(stmts.deleteExcessiveCustomers).param("w", whCount).update();
        } else {
            for (int c_w_id = existingWh + 1; c_w_id <= whCount; c_w_id++) {
                var customers = new ArrayList<Customer>(); // 30k inserts per batch
                for (int c_d_id = 1; c_d_id <= Constants.DIST_PER_WH; c_d_id++) {
                    for (int c_id = 1; c_id <= Constants.CUST_PER_DIST; c_id++) {
                        customers.add(Customer.makeOne(c_id, c_d_id, c_w_id));
                    }
                }
                jdbcTemplate.batchUpdate(stmts.insertCustomers, SqlParameterSourceUtils.createBatch(customers));
            }


        }
        checkTableRowCount(tables.customer(), whCount * Constants.DIST_PER_WH * Constants.CUST_PER_DIST);
    }

    final protected void initHistories(int whCount) {
        // for each customer, keep only 1 earliest history entry
        jdbcClient.sql(deleteExcessiveHistoriesStmt()).update();

        int existingWh = jdbcClient.sql(stmts.countHistoryCustomerWarehouses).query(Integer.class).single();
        if (existingWh > whCount) {
            jdbcClient.sql(stmts.deleteExcessiveHistories).param("w", whCount).update();
        } else {
            for (int w_id = existingWh + 1; w_id <= whCount; w_id++) {
                var histories = new ArrayList<History>(); // 30k inserts per batch
                for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                    for (int c_id = 1; c_id <= Constants.CUST_PER_DIST; c_id++) {
                        histories.add(
                                new History(c_id, d_id, w_id, d_id, w_id, new Timestamp(System.currentTimeMillis()), 10,
                                        Routines.randomStr(Routines.randomNumber(10, 24))));
                    }
                }
                jdbcTemplate.batchUpdate(stmts.insertHistories, SqlParameterSourceUtils.createBatch(histories));
            }
        }

        checkTableRowCount(tables.history(), whCount * Constants.DIST_PER_WH * Constants.CUST_PER_DIST);
    }

    final protected void initOrders(int whCount, boolean clearHistories) {
        // Remove orders added during benchmarking
        if (clearHistories) {
            jdbcClient.sql(stmts.deleteBenchmarkTimeOrders).param("max_init_oid", Constants.CUST_PER_DIST).update();
        }

        int existingWh = jdbcClient.sql(stmts.countOrderWarehouses).query(Integer.class).single();
        if (existingWh > whCount) {
            jdbcClient.sql(stmts.deleteExcessiveOrders).param("w", whCount).update();
        } else {
            for (int w_id = existingWh + 1; w_id <= whCount; w_id++) {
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
                        orders.add(Order.makeOne(o_id, w_id, d_id, c_ids[o_id - 1]));
                    }
                }

                jdbcTemplate.batchUpdate(stmts.insertOrders, SqlParameterSourceUtils.createBatch(orders));
            }
        }

        if (clearHistories) {
            checkTableRowCount(tables.order(), whCount * Constants.DIST_PER_WH * Constants.CUST_PER_DIST);
        }
    }

    final protected void initNewOrders(int whCount, boolean clearHistories) {
        // Rows in new order table will be removed during benchmarking. We cannot reset it by simply deleting excessive
        // rows. So we re-init it.
        if (clearHistories) {
            jdbcClient.sql(stmts.deleteAllNewOrders).update();

            for (int w_id = 1; w_id <= whCount; w_id++) {
                var newOrders = new ArrayList<NewOrder>();  // 9k inserts per batch
                for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                    for (int o_id = 1; o_id <= Constants.CUST_PER_DIST; o_id++) {
                        // 900 rows in the NEW-ORDER table corresponding to the last
                        // 900 rows in the ORDER table for that district (i.e.,
                        // with NO_O_ID between 2,101 and 3,000)
                        if (o_id >= Constants.FIRST_UNPROCESSED_O_ID) {
                            newOrders.add(new NewOrder(w_id, d_id, o_id));
                        }
                    }
                }
                jdbcTemplate.batchUpdate(stmts.insertNewOrders, SqlParameterSourceUtils.createBatch(newOrders));
            }
        }
    }

    final protected void initOrderLines(int whCount, boolean clearHistories) {
        if (clearHistories) {
            jdbcClient.sql(stmts.deleteBenchmarkTimeOrderLines).param("max_init_oid", Constants.CUST_PER_DIST).update();
        }

        int existingWh = jdbcClient.sql(stmts.countOrderLineWarehouses).query(Integer.class).single();
        if (existingWh > whCount) {
            jdbcClient.sql(stmts.deleteExcessiveOrderLines).param("w", whCount).update();
        } else {
            for (int w_id = existingWh + 1; w_id <= whCount; w_id++) {
                for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                    var orderLines = new ArrayList<OrderLine>();  // approximately 30k inserts per batch
                    for (int o_id = 1; o_id <= Constants.CUST_PER_DIST; o_id++) {
                        var count = Routines.getRandomCount(w_id, o_id, d_id);
                        for (int l = 1; l <= count; l++) {
                            orderLines.add(OrderLine.makeOne(w_id, d_id, o_id, l));
                        }
                    }
                    jdbcTemplate.batchUpdate(stmts.insertOrderLines, SqlParameterSourceUtils.createBatch(orderLines));
                }
            }
        }

        if (clearHistories) {
            checkTableRowCount(tables.orderLine(), whCount * Constants.DIST_PER_WH * Constants.CUST_PER_DIST * 5,
                    whCount * Constants.DIST_PER_WH * Constants.CUST_PER_DIST * 15);
        }
    }

    private void timeIt(Runnable runnable, String task) {
        long start = System.currentTimeMillis();
        runnable.run();
        long end = System.currentTimeMillis();
        Logger logger = LoggerFactory.getLogger(getClass());
        logger.info("Finished {} in {} ms", task, end - start);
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

    private void checkTableRowCount(String table, int expectedLow, int expectedHigh) {
        boolean asExpected = jdbcClient.sql("select count(*) >= :low and count(*) <= :high from " + table)
                .param("low", expectedLow)
                .param("high", expectedHigh)
                .query(Boolean.class)
                .single();
        if (!asExpected) {
            throw new RuntimeException("Incorrect number of final rows in " + table + " table.");
        }
    }
}
