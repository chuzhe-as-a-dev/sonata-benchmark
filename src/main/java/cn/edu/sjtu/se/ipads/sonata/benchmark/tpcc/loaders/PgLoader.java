package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.*;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.MysqlStatements;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.PgStatements;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.namedparam.SqlParameterSourceUtils;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class PgLoader extends BaseLoader {
    public PgLoader(@Qualifier("pgDataSource") DataSource pgDataSource) {
        super(pgDataSource, new PgStatements());
    }

    @Override
    protected void preInit() {
        jdbcClient.sql(PgStatements.SCHEMA_DDL).update();
    }

    @Override
    protected void initCustomerIndex() {
        jdbcClient.sql(statements.customerIdxDdl()).update();
    }

    @Override
    protected void initItems() {
        int existingSize = jdbcClient.sql("select count(*) from tpcc.item").query(Integer.class).single();
        if (existingSize == Constants.ITEM_COUNT) {
            return;
        }

        // It's impossible to have a different size, by TPC-C, so we repopulate from scratch
        // noinspection SqlWithoutWhere
        jdbcClient.sql("delete from tpcc.item").update();

        var items = new ArrayList<Item>();
        for (int i_id = 1; i_id <= Constants.ITEM_COUNT; i_id++) {
            items.add(Item.makeOne(i_id));
        }
        namedParameterJdbcTemplate.batchUpdate("""
                        insert into tpcc.item(i_id, i_name, i_price, i_data, i_im_id)
                        values (:i_id, :i_name, :i_price, :i_data, :i_im_id)""",
                SqlParameterSourceUtils.createBatch(items));
    }

    @Override
    protected void initWarehouses(int whCount) {
        int existingSize = jdbcClient.sql("select count(*) from tpcc.warehouse")
                .query(Integer.class)
                .single();
        if (existingSize > whCount) {
            jdbcClient.sql("delete from tpcc.warehouse where w_id > :wh").param("wh", whCount).update();
        } else {
            var warehouses = new ArrayList<Warehouse>();
            for (int w_id = existingSize + 1; w_id <= whCount; w_id++) {
                warehouses.add(Warehouse.makeOne(w_id));
            }

            namedParameterJdbcTemplate.batchUpdate("""
                            insert into tpcc.warehouse (w_id, w_ytd, w_tax, w_name, w_street_1, w_street_2, w_city, w_state, w_zip)
                            values (:w_id, :w_ytd, :w_tax, :w_name, :w_street_1, :w_street_2, :w_city, :w_state, :w_zip)""",
                    SqlParameterSourceUtils.createBatch(warehouses));
        }

        boolean asExpected = jdbcClient.sql("select count(*) = :expected from tpcc.warehouse")
                .param("expected", whCount)
                .query(Boolean.class)
                .single();
        if (!asExpected) {
            throw new RuntimeException("Incorrect number of final rows in warehouse table.");
        }
    }

    @Override
    protected void initStocks(int whCount) {
        int existingWh = jdbcClient.sql("select count(distinct s_w_id) from tpcc.stock")
                .query(Integer.class)
                .single();
        if (existingWh > whCount) {
            jdbcClient.sql("delete from tpcc.stock where s_w_id > :w").param("w", whCount).update();
        } else {
            for (int s_w_id = existingWh + 1; s_w_id <= whCount; s_w_id++) {
                var stocks = new ArrayList<Stock>(); // 100k inserts per batch

                for (int s_i_id = 1; s_i_id <= Constants.ITEM_COUNT; s_i_id++) {
                    stocks.add(Stock.makeOne(s_i_id, s_w_id));
                }

                namedParameterJdbcTemplate.batchUpdate("""
                                insert into tpcc.stock (s_w_id, s_i_id, s_quantity, s_ytd, s_order_cnt, s_remote_cnt, s_data, s_dist_01, s_dist_02, s_dist_03, s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_dist_09, s_dist_10)
                                VALUES (:s_w_id, :s_i_id, :s_quantity, :s_ytd, :s_order_cnt, :s_remote_cnt, :s_data, :s_dist_01, :s_dist_02, :s_dist_03, :s_dist_04, :s_dist_05, :s_dist_06, :s_dist_07, :s_dist_08, :s_dist_09, :s_dist_10)""",
                        SqlParameterSourceUtils.createBatch(stocks));
            }

        }

        boolean asExpected = jdbcClient.sql("select count(*) = :expected from tpcc.stock")
                .param("expected", whCount * Constants.ITEM_COUNT)
                .query(Boolean.class)
                .single();
        if (!asExpected) {
            throw new RuntimeException("Incorrect number of final rows in stock table.");
        }
    }

    @Override
    protected void initDistricts(int whCount) {
        int existingWh = jdbcClient.sql("select count(distinct d_w_id) from tpcc.district")
                .query(Integer.class)
                .single();
        if (existingWh > whCount) {
            jdbcClient.sql("delete from tpcc.district where d_w_id > :w").param("w", whCount).update();
        } else {
            var districts = new ArrayList<District>();
            for (int d_w_id = existingWh + 1; d_w_id <= whCount; d_w_id++) {
                for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                    districts.add(District.makeOne(d_id, d_w_id));
                }
            }

            namedParameterJdbcTemplate.batchUpdate("""
                            insert into tpcc.district (d_w_id, d_id, d_ytd, d_tax, d_next_o_id, d_name, d_street_1, d_street_2, d_city, d_state, d_zip)
                            VALUES (:d_w_id, :d_id, :d_ytd, :d_tax, :d_next_o_id, :d_name, :d_street_1, :d_street_2, :d_city, :d_state, :d_zip)""",
                    SqlParameterSourceUtils.createBatch(districts));
        }

        boolean asExpected = jdbcClient.sql("select count(*) = :expected from tpcc.district")
                .param("expected", whCount * Constants.DIST_PER_WH)
                .query(Boolean.class)
                .single();
        if (!asExpected) {
            throw new RuntimeException("Incorrect number of final rows in district table.");
        }
    }

    @Override
    protected void initCustomers(int whCount) {
        int existingWh = jdbcClient.sql("select count(distinct c_w_id) from tpcc.customer")
                .query(Integer.class)
                .single();
        if (existingWh > whCount) {
            jdbcClient.sql("delete from tpcc.customer where c_w_id > :w").param("w", whCount).update();
        } else {
            for (int c_w_id = existingWh + 1; c_w_id <= whCount; c_w_id++) {
                var customers = new ArrayList<Customer>(); // 30k inserts per batch

                for (int c_d_id = 1; c_d_id <= Constants.DIST_PER_WH; c_d_id++) {
                    for (int c_id = 1; c_id <= Constants.CUST_PER_DIST; c_id++) {
                        customers.add(Customer.makeOne(c_id, c_d_id, c_w_id));
                    }
                }

                namedParameterJdbcTemplate.batchUpdate("""
                                insert into tpcc.customer (c_w_id, c_d_id, c_id, c_discount, c_credit, c_last, c_first, c_credit_lim, c_balance, c_ytd_payment, c_payment_cnt, c_delivery_cnt, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_middle, c_data)
                                VALUES (:c_w_id, :c_d_id, :c_id, :c_discount, :c_credit, :c_last, :c_first, :c_credit_lim, :c_balance, :c_ytd_payment, :c_payment_cnt, :c_delivery_cnt, :c_street_1, :c_street_2, :c_city, :c_state, :c_zip, :c_phone, :c_middle, :c_data)""",
                        SqlParameterSourceUtils.createBatch(customers));
            }

        }

        boolean asExpected = jdbcClient.sql("select count(*) = :expected from tpcc.customer")
                .param("expected", whCount * Constants.DIST_PER_WH * Constants.CUST_PER_DIST)
                .query(Boolean.class)
                .single();
        if (!asExpected) {
            throw new RuntimeException("Incorrect number of final rows in customer table.");
        }
    }

    @Override
    protected void initHistories(int whCount) {
        // for each customer, keep only 1 earliest history entry
        jdbcClient.sql("""
                WITH numbered_history AS
                         (SELECT h_c_id                                                                      as cid,
                                 h_c_d_id                                                                    as cdid,
                                 h_c_w_id                                                                    as cwid,
                                 ROW_NUMBER() OVER (PARTITION BY h_c_id, h_c_d_id, h_c_w_id order by h_data) as rn
                          FROM tpcc.history)
                delete
                from tpcc.history h
                where exists(select 1
                             from numbered_history n
                             where h.h_c_id = n.cid
                               and h.h_c_d_id = n.cdid
                               and h.h_c_w_id = n.cwid
                               and n.rn > 1)""").update();

        int existingWh = jdbcClient.sql("select count(distinct h_c_w_id) from tpcc.history")
                .query(Integer.class)
                .single();
        if (existingWh > whCount) {
            jdbcClient.sql("delete from tpcc.history where h_c_w_id > :w").param("w", whCount).update();
        } else {
            for (int w_id = existingWh + 1; w_id <= whCount; w_id++) {
                var histories = new ArrayList<History>(); // 30k inserts per batch

                for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
                    for (int c_id = 1; c_id <= Constants.CUST_PER_DIST; c_id++) {
                        histories.add(new History(c_id,
                                d_id,
                                w_id,
                                d_id,
                                w_id,
                                new Timestamp(System.currentTimeMillis()),
                                10,
                                Routines.randomStr(Routines.randomNumber(10, 24))));
                    }
                }

                namedParameterJdbcTemplate.batchUpdate("""
                                insert into tpcc.history (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_amount, h_data)
                                VALUES (:h_c_id, :h_c_d_id, :h_c_w_id, :h_d_id, :h_w_id, :h_amount, :h_data)""",
                        SqlParameterSourceUtils.createBatch(histories));
            }
        }

        boolean asExpected = jdbcClient.sql("select count(*) = :expected from tpcc.history")
                .param("expected", whCount * Constants.DIST_PER_WH * Constants.CUST_PER_DIST)
                .query(Boolean.class)
                .single();
        if (!asExpected) {
            throw new RuntimeException("Incorrect number of final rows in history table.");
        }
    }

    @Override
    protected void initOrders(int whCount) {
        // Remove orders added during benchmarking
        jdbcClient.sql("delete from tpcc.\"order\" where o_id > :max_init_oid")
                .param("max_init_oid", Constants.CUST_PER_DIST)
                .update();

        int existingWh = jdbcClient.sql("select count(distinct o_w_id) from tpcc.\"order\"")
                .query(Integer.class)
                .single();
        if (existingWh > whCount) {
            jdbcClient.sql("delete from tpcc.\"order\" where o_w_id > :w").param("w", whCount).update();
        } else {
            for (int w_id = existingWh + 1; w_id <= whCount; w_id++) {
                var orders = new ArrayList<Order>();  // approximately 30k inserts per batch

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

                namedParameterJdbcTemplate.batchUpdate("""
                                insert into tpcc."order" (o_w_id, o_d_id, o_id, o_c_id, o_carrier_id, o_ol_cnt, o_all_local)
                                VALUES (:o_w_id, :o_d_id, :o_id, :o_c_id, :o_carrier_id, :o_ol_cnt, :o_all_local)""",
                        SqlParameterSourceUtils.createBatch(orders));
            }
        }

        boolean asExpected = jdbcClient.sql("select count(*) = :expected from tpcc.\"order\"")
                .param("expected", whCount * Constants.DIST_PER_WH * Constants.CUST_PER_DIST)
                .query(Boolean.class)
                .single();
        if (!asExpected) {
            throw new RuntimeException("Incorrect number of final rows in order table.");
        }
    }

    @Override
    protected void initNewOrders(int whCount) {
        // Rows in new order table will be removed during benchmarking. We cannot reset it by simply deleting excessive
        // rows. So we re-init it.

        // noinspection SqlWithoutWhere
        jdbcClient.sql("delete from tpcc.new_order").update();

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

            namedParameterJdbcTemplate.batchUpdate("""
                    insert into tpcc.new_order (no_w_id, no_d_id, no_o_id)
                    VALUES (:no_w_id, :no_d_id, :no_o_id)""", SqlParameterSourceUtils.createBatch(newOrders));
        }
    }

    @Override
    protected void initOrderLines(int whCount) {
        jdbcClient.sql("delete from tpcc.order_line where ol_o_id > :max_init_oid")
                .param("max_init_oid", Constants.CUST_PER_DIST)
                .update();

        int existingWh = jdbcClient.sql("select count(distinct ol_w_id) from tpcc.order_line")
                .query(Integer.class)
                .single();
        if (existingWh > whCount) {
            jdbcClient.sql("delete from tpcc.order_line where ol_w_id > :w").param("w", whCount).update();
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

                    namedParameterJdbcTemplate.batchUpdate("""
                                    insert into tpcc.order_line (ol_w_id, ol_d_id, ol_o_id, ol_number, ol_i_id, ol_delivery_d, ol_amount, ol_supply_w_id, ol_quantity, ol_dist_info)
                                    VALUES (:ol_w_id, :ol_d_id, :ol_o_id, :ol_number, :ol_i_id, :ol_delivery_d, :ol_amount, :ol_supply_w_id, :ol_quantity, :ol_dist_info)""",
                            SqlParameterSourceUtils.createBatch(orderLines));
                }
            }
        }

        boolean asExpected = jdbcClient.sql("select count(*) >= :low and count(*) <= :high from tpcc.order_line")
                .param("low", whCount * Constants.DIST_PER_WH * Constants.CUST_PER_DIST * 5)
                .param("high", whCount * Constants.DIST_PER_WH * Constants.CUST_PER_DIST * 15)
                .query(Boolean.class)
                .single();
        if (!asExpected) {
            throw new RuntimeException("Incorrect number of final rows in order table.");
        }
    }
}
