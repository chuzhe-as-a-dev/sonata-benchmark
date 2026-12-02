package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.*;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.ddl.*;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml.Dml;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml.EpoxyDml;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml.OrdinaryDml;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.*;
import jakarta.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallbackWithoutResult;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants.*;

@Slf4j
public abstract class Loader {
    protected final JdbcClient jdbcClient;
    protected final Ddl ddl;
    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final Tables tables;
    private final Dml dml;

    public Loader(PlatformTransactionManager transactionManager, DataSource DataSource, Tables tables, Ddl ddl,
            Dml dml) {
        jdbcClient = JdbcClient.create(DataSource);
        jdbcTemplate = new NamedParameterJdbcTemplate(DataSource);
        transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.setTimeout(60);

        this.ddl = ddl;
        this.tables = tables;
        this.dml = dml;
    }

    final public void dropTables(int whCount) {
        for (int wId = 1; wId <= whCount; wId++) {
            jdbcClient.sql(dml.dropTable(tables.orderLine(wId))).update();
            jdbcClient.sql(dml.dropTable(tables.newOrder(wId))).update();
            jdbcClient.sql(dml.dropTable(tables.order(wId))).update();
            jdbcClient.sql(dml.dropTable(tables.history(wId))).update();
            jdbcClient.sql(dml.dropTable(tables.customer(wId))).update();
            jdbcClient.sql(dml.dropTable(tables.district(wId))).update();
            jdbcClient.sql(dml.dropTable(tables.stock(wId))).update();
            jdbcClient.sql(dml.dropTable(tables.item(wId))).update();
            jdbcClient.sql(dml.dropTable(tables.warehouse(wId))).update();
        }
    }

    final public void init(int whCount, boolean clearHistories) throws Exception {
        createSchema();

        for (int wId = 1; wId <= whCount; wId++) {
            ddl.item(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.warehouse(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.stock(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.district(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.customer(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.history(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.order(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.newOrder(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
            ddl.orderLine(wId).forEach((stmt) -> jdbcClient.sql(stmt).update());
        }

        Routines.timeIt(() -> {
            initItems(whCount);
            return null;
        }, "Items init", getClass());
        Routines.timeIt(() -> {
            initWarehouses(whCount);
            return null;
        }, "Warehouses init", getClass());
        Routines.timeIt(() -> {
            initStocks(whCount);
            return null;
        }, "Stocks init", getClass());
        Routines.timeIt(() -> {
            initDistricts(whCount, clearHistories);
            return null;
        }, "Districts init", getClass());
        Routines.timeIt(() -> {
            initCustomers(whCount);
            return null;
        }, "Customers init", getClass());
        if (clearHistories) {
            Routines.timeIt(() -> {
                initHistories(whCount);
                return null;
            }, "Histories init", getClass());
        }
        Routines.timeIt(() -> {
            initOrders(whCount, clearHistories);
            return null;
        }, "Orders init", getClass());
        Routines.timeIt(() -> {
            initNewOrders(whCount, clearHistories);
            return null;
        }, "NewOrders init", getClass());
        Routines.timeIt(() -> {
            initOrderLines(whCount, clearHistories);
            return null;
        }, "OrderLines init", getClass());

        // GC here because many small objects are created, especially at 1st init or when wh count increases.
        System.gc();
    }

    public void createSchema() {
    }

    final protected void initItems(int whCount) {
        // The item details are not exactly the same across databases. They have the same IDs though, so txn
        // behavior-wise it's not distinguishable, so we are not "fixing" it.

        int wId = 1;
        loadForWarehouse(tables.item(wId), "i_id", Constants.ITEM_COUNT, () -> {
            var items = new ArrayList<Item>();
            for (int i_id = 1; i_id <= Constants.ITEM_COUNT; i_id++) {
                items.add(Item.makeOne(i_id));
            }
            jdbcTemplate.batchUpdate(dml.insertWarehouseOneItems(), SqlParameterSourceUtils.createBatch(items));
            return items.size();
        }, null);

        for (wId = 2; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.item(wId), "i_id", Constants.ITEM_COUNT,
                    () -> jdbcClient.sql(dml.insertOtherWarehouseItems(finalWId)).update(), null);
        }
    }

    final protected void initWarehouses(int whCount) {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.warehouse(wId), "w_id", 1, () -> jdbcClient.sql(dml.insertWarehouses(finalWId))
                            .paramSource(Warehouse.makeOne(finalWId))
                            .update(),
                    () -> jdbcClient.sql(dml.restoreWarehouses(finalWId)).param("init_ytd", INITIAL_WH_YTD).update());
        }
    }

    final protected void initStocks(int whCount) {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.stock(wId), "s_w_id, s_i_id", Constants.ITEM_COUNT, () -> {
                var stocks = new ArrayList<Stock>(); // 100k inserts per batch
                for (int s_i_id = 1; s_i_id <= Constants.ITEM_COUNT; s_i_id++) {
                    stocks.add(Stock.makeOne(s_i_id, finalWId));
                }
                jdbcTemplate.batchUpdate(dml.insertStocks(finalWId), SqlParameterSourceUtils.createBatch(stocks));
                return stocks.size();
            }, () -> jdbcClient.sql(dml.restoreStocks(finalWId)).param("init_ytd", 0).param("init_cnt", 0).update());
        }
    }

    final protected void initDistricts(int whCount, boolean clearHistories) {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.district(wId), "d_w_id, d_id", Constants.DIST_PER_WH, () -> {
                var districts = new ArrayList<District>();
                for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                    districts.add(District.makeOne(d_id, finalWId));
                }
                jdbcTemplate.batchUpdate(dml.insertDistricts(finalWId), SqlParameterSourceUtils.createBatch(districts));
                return districts.size();
            }, () -> jdbcClient.sql(dml.restoreDistricts(finalWId)).param("init_ytd", INITIAL_DIST_YTD).update());

            if (clearHistories) {
                int removed = jdbcClient.sql(dml.resetDistrictOrderId(wId))
                        .param("d_next_o_id", Constants.CUST_PER_DIST + 1)
                        .update();
                if (removed > 0) {
                    log.info("{} rows updated from {}", removed, tables.district(wId));
                }
            }
        }
    }

    final protected void initCustomers(int whCount) {
        for (int wId = 1; wId <= whCount; wId++) {
            int finalWId = wId;
            loadForWarehouse(tables.customer(wId), "c_w_id, c_d_id, c_id",
                    Constants.DIST_PER_WH * Constants.CUST_PER_DIST, () -> {
                        var customers = new ArrayList<Customer>(); // 30k inserts per batch
                        for (int c_d_id = 1; c_d_id <= Constants.DIST_PER_WH; c_d_id++) {
                            for (int c_id = 1; c_id <= Constants.CUST_PER_DIST; c_id++) {
                                customers.add(Customer.makeOne(c_id, c_d_id, finalWId));
                            }
                        }
                        jdbcTemplate.batchUpdate(dml.insertCustomers(finalWId),
                                SqlParameterSourceUtils.createBatch(customers));
                        return customers.size();
                    }, () -> jdbcClient.sql(dml.restoreCustomers(finalWId))
                            .param("init_bal", INITIAL_CUST_BALANCE)
                            .param("init_ytd", INITIAL_CUST_YTD)
                            .param("init_cnt", INITIAL_CUST_PAY_CNT)
                            .update());
        }
    }

    final protected void initHistories(int whCount) {
        for (int wId = 1; wId <= whCount; wId++) {
            // for each customer, keep only 1 earliest history entry
            int removed = jdbcClient.sql(dml.deleteExcessiveHistories(wId)).param("home_w_id", wId).update();
            if (removed > 0) {
                log.info("{} rows removed from {}", removed, tables.history(wId));
            }

            int finalWId = wId;
            loadForWarehouse(tables.history(wId), "h_c_id, h_c_d_id, h_c_w_id, h_date",
                    Constants.DIST_PER_WH * Constants.CUST_PER_DIST, () -> {
                        var histories = new ArrayList<History>(); // 30k inserts per batch
                        for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                            for (int c_id = 1; c_id <= Constants.CUST_PER_DIST; c_id++) {
                                histories.add(History.makeOne(c_id, d_id, finalWId));
                            }
                        }
                        jdbcTemplate.batchUpdate(dml.insertHistories(finalWId),
                                SqlParameterSourceUtils.createBatch(histories));
                        return histories.size();
                    }, null);
        }
    }

    final protected void initOrders(int whCount, boolean clearHistories) {
        for (int wId = 1; wId <= whCount; wId++) {
            // Remove orders added during benchmarking
            if (clearHistories) {
                int removed = jdbcClient.sql(dml.deleteBenchmarkTimeOrders(wId))
                        .param("max_init_oid", Constants.CUST_PER_DIST)
                        .update();
                if (removed > 0) {
                    log.info("{} rows removed from {}", removed, tables.order(wId));
                }
            }

            int finalWId = wId;
            loadForWarehouse(tables.order(wId), "o_w_id, o_d_id, o_id", Constants.DIST_PER_WH * Constants.CUST_PER_DIST,
                    clearHistories, clearHistories, () -> {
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
                        return orders.size();
                    }, null);
        }
    }

    final protected void initNewOrders(int whCount, boolean clearHistories) {
        for (int wId = 1; wId <= whCount; wId++) {
            // skip is this warehouse is not used
            var changed = jdbcClient.sql(dml.checkAnyNewOrderChanged(wId))
                    .param("min", FIRST_UNPROCESSED_O_ID)
                    .param("max", CUST_PER_DIST)
                    .query(Boolean.class)
                    .optional();

            if (changed.isPresent() && !changed.get()) {
                continue;
            }

            // Remove orders added during benchmarking
            if (clearHistories) {
                int removed = jdbcClient.sql(dml.deleteAllNewOrders(wId)).update();
                if (removed > 0) {
                    log.info("{} rows removed from {}", removed, tables.newOrder(wId));
                }
            }

            int finalWId = wId;
            loadForWarehouse(tables.newOrder(wId), "no_w_id, no_d_id, no_o_id",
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
                        return newOrders.size();
                    }, null);
        }
    }

    final protected void initOrderLines(int whCount, boolean clearHistories) {
        for (int wId = 1; wId <= whCount; wId++) {
            if (clearHistories) {
                int removed = jdbcClient.sql(dml.deleteBenchmarkTimeOrderLines(wId))
                        .param("max_init_oid", Constants.CUST_PER_DIST)
                        .update();
                if (removed > 0) {
                    log.info("{} rows removed from {}", removed, tables.orderLine(wId));
                }
            }

            int finalWId = wId;
            loadForWarehouse(tables.orderLine(wId), "ol_w_id, ol_d_id, ol_o_id, ol_number",
                    Constants.DIST_PER_WH * Constants.CUST_PER_DIST * 5,
                    Constants.DIST_PER_WH * Constants.CUST_PER_DIST * 15, clearHistories, clearHistories, () -> {
                        int loaded = 0;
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
                            loaded += orderLines.size();
                        }
                        return loaded;
                    });

            boolean consistent = jdbcClient.sql(dml.checkOrderLineItemCounts(wId)).query(Boolean.class).single();
            if (!consistent) {
                throw new RuntimeException(
                        "Order line item counts are inconsistent between order and order line table.");
            }
        }
    }

    private void loadForWarehouse(String table, String pk, int ultimateSize, Supplier<Integer> loader,
            Supplier<Integer> restorer) {
        loadForWarehouse(table, pk, ultimateSize, true, true, loader, restorer);
    }

    private void loadForWarehouse(String table, String pk, int ultimateSize, boolean nullOrUltimateSizeBeforeInit,
            boolean ultimateSizeAfterInit, Supplier<Integer> loader, Supplier<Integer> restorer) {
        transactionTemplate.execute(new TransactionCallbackWithoutResult() {

            @Override
            protected void doInTransactionWithoutResult(@Nullable TransactionStatus status) {
                int existingSize = jdbcClient.sql(dml.countTable(table, pk)).query(Integer.class).single();
                if (existingSize == 0) {
                    int loaded = loader.get();
                    if (loaded > 0) {
                        log.info("{} rows loaded for {}", loaded, table);
                    }
                } else {
                    if (nullOrUltimateSizeBeforeInit && existingSize != ultimateSize) {
                        throw new RuntimeException("Unexpected number of %s rows before init".formatted(table));
                    }

                    if (restorer != null) {
                        int restored = restorer.get();
                        if (restored > 0) {
                            log.info("{} rows restored for {}", restored, table);
                        }
                    }
                }

                if (ultimateSizeAfterInit) {
                    checkTableRowCount(table, pk, ultimateSize);
                }

                intermediateClean();
            }

        });
    }

    @SuppressWarnings("SameParameterValue")
    private void loadForWarehouse(String table, String pk, int ultimateSizeLow, int ultimateSizeHigh,
            boolean nullOrUltimateSizeBeforeInit, boolean ultimateSizeAfterInit, Supplier<Integer> loader) {
        transactionTemplate.execute(new TransactionCallbackWithoutResult() {

            @Override
            protected void doInTransactionWithoutResult(@Nullable TransactionStatus status) {
                int existingSize = jdbcClient.sql(dml.countTable(table, pk)).query(Integer.class).single();
                if (existingSize == 0) {
                    try {
                        int loaded = loader.get();
                        if (loaded > 0) {
                            log.info("{} rows loaded for {}", loaded, table);
                        }
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                } else {
                    if (nullOrUltimateSizeBeforeInit &&
                        (existingSize < ultimateSizeLow || existingSize > ultimateSizeHigh)) {
                        throw new RuntimeException("Unexpected number of %s rows before init".formatted(table));
                    }
                }

                if (ultimateSizeAfterInit) {
                    checkTableRowCount(table, pk, ultimateSizeLow, ultimateSizeHigh);
                }

                intermediateClean();
            }

        });
    }

    private void checkTableRowCount(String table, String pk, int expected) {
        int size = jdbcClient.sql(dml.countTable(table, pk)).query(Integer.class).single();
        if (size != expected) {
            throw new RuntimeException("Incorrect number of final rows in %s table.".formatted(table));
        }
    }

    private void checkTableRowCount(String table, String pk, int expectedLow, int expectedHigh) {
        int size = jdbcClient.sql(dml.countTable(table, pk)).query(Integer.class).single();
        if (size < expectedLow || size > expectedHigh) {
            throw new RuntimeException("Incorrect number of final rows in %s table.".formatted(table));
        }
    }

    protected void intermediateClean() {
    }

    @Component
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
    public static class MysqlOrdinary extends Loader {

        public MysqlOrdinary(@Qualifier("mysqlTxManager") PlatformTransactionManager transactionManager,
                @Qualifier("mysqlDataSource") DataSource dataSource, MysqlTables tables, MysqlDdl ddl) {
            super(transactionManager, dataSource, tables, ddl, new OrdinaryDml(tables));
        }

        @Override
        protected void intermediateClean() {
            Routines.cleanMysqlBinLogs(jdbcClient);
        }

    }

    @Component
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
    public static class MysqlEpoxy extends Loader {

        public MysqlEpoxy(@Qualifier("mysqlTxManager") PlatformTransactionManager transactionManager,
                @Qualifier("mysqlDataSource") DataSource dataSource, MysqlEpoxyTables tables, MysqlEpoxyDdl ddl) {
            super(transactionManager, dataSource, tables, ddl, new EpoxyDml(tables));
        }

        @Override
        protected void intermediateClean() {
            Routines.cleanMysqlBinLogs(jdbcClient);
        }

    }

    @Component
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
    public static class PgOrdinary extends Loader {

        public PgOrdinary(@Qualifier("pgTxManager") PlatformTransactionManager transactionManager,
                @Qualifier("pgDataSource") DataSource dataSource, PgTables tables, PgDdl ddl) {
            super(transactionManager, dataSource, tables, ddl, new OrdinaryDml(tables));
        }

        @Override
        public void createSchema() {
            jdbcClient.sql(PgDdl.SCHEMA_DDL).update();
        }

    }

    @Component
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
    public static class PgEpoxy extends Loader {

        public PgEpoxy(@Qualifier("pgTxManager") PlatformTransactionManager transactionManager,
                @Qualifier("pgDataSource") DataSource dataSource, PgEpoxyTables tables, PgEpoxyDdl ddl) {
            super(transactionManager, dataSource, tables, ddl, new EpoxyDml(tables));
        }

        @Override
        public void createSchema() {
            jdbcClient.sql(((PgEpoxyDdl) ddl).schema()).update();
        }

    }

}
