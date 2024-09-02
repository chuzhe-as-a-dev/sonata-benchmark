package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Tables;

public class Stmts {
    final String countItems;
    @SuppressWarnings("SqlWithoutWhere")
    final String deleteAllItems;
    //language=GenericSQL
    final String insertItems;

    final String countWarehouses;
    final String deleteExcessiveWarehouses;
    //language=GenericSQL
    final String insertWarehouses;

    final String countStockWarehouses;
    final String deleteExcessiveStocks;
    //language=GenericSQL
    final String insertStocks;

    final String countDistrictWarehouses;
    final String deleteExcessiveDistricts;
    //language=GenericSQL
    final String insertDistricts;

    final String countCustomerWarehouses;
    final String deleteExcessiveCustomers;
    //language=GenericSQL
    final String insertCustomers;

    final String countHistoryCustomerWarehouses;
    final String deleteExcessiveHistories;
    //language=GenericSQL
    final String insertHistories;

    final String deleteBenchmarkTimeOrders;
    final String countOrderWarehouses;
    final String deleteExcessiveOrders;
    //language=GenericSQL
    final String insertOrders;

    @SuppressWarnings("SqlWithoutWhere")
    final String deleteAllNewOrders;
    final String insertNewOrders;

    final String deleteBenchmarkTimeOrderLines;
    final String countOrderLineWarehouses;
    final String deleteExcessiveOrderLines;
    final String getOrderLineItemCounts;
    //language=GenericSQL
    final String insertOrderLines;
    final String checkOrderLineItemCounts;

    public Stmts(Tables tables) {
        this.countItems = "select count(*) from " + tables.item();
        this.deleteAllItems = "delete from " + tables.item();
        this.insertItems = """
                insert into %s (i_id, i_name, i_price, i_data, i_im_id)
                values (:i_id, :i_name, :i_price, :i_data, :i_im_id)""".formatted(tables.item());
        this.countWarehouses = "select count(*) from " + tables.warehouse();
        this.deleteExcessiveWarehouses = "delete from " + tables.warehouse() + " where w_id > :wh";
        this.insertWarehouses = """
                insert into %s (w_id, w_ytd, w_tax, w_name, w_street_1, w_street_2, w_city, w_state, w_zip)
                values (:w_id, :w_ytd, :w_tax, :w_name, :w_street_1, :w_street_2, :w_city, :w_state, :w_zip)""".formatted(
                tables.warehouse());
        this.countStockWarehouses = "select count(distinct s_w_id) from " + tables.stock();
        this.deleteExcessiveStocks = "delete from " + tables.stock() + " where s_w_id > :w";
        this.insertStocks = """
                insert into %s (s_w_id, s_i_id, s_quantity, s_ytd, s_order_cnt, s_remote_cnt, s_data, s_dist_01, s_dist_02, s_dist_03, s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_dist_09, s_dist_10)
                values (:s_w_id, :s_i_id, :s_quantity, :s_ytd, :s_order_cnt, :s_remote_cnt, :s_data, :s_dist_01, :s_dist_02, :s_dist_03, :s_dist_04, :s_dist_05, :s_dist_06, :s_dist_07, :s_dist_08, :s_dist_09, :s_dist_10)""".formatted(
                tables.stock());
        this.countDistrictWarehouses = "select count(distinct d_w_id) from " + tables.district();
        this.deleteExcessiveDistricts = "delete from " + tables.district() + " where d_w_id > :w";
        this.insertDistricts = """
                insert into %s (d_w_id, d_id, d_ytd, d_tax, d_next_o_id, d_name, d_street_1, d_street_2, d_city, d_state, d_zip)
                values (:d_w_id, :d_id, :d_ytd, :d_tax, :d_next_o_id, :d_name, :d_street_1, :d_street_2, :d_city, :d_state, :d_zip)""".formatted(
                tables.district());
        this.countCustomerWarehouses = "select count(distinct c_w_id) from " + tables.customer();
        this.deleteExcessiveCustomers = "delete from " + tables.customer() + " where c_w_id > :w";
        this.insertCustomers = """
                insert into %s (c_w_id, c_d_id, c_id, c_discount, c_credit, c_last, c_first, c_credit_lim, c_balance, c_ytd_payment, c_payment_cnt, c_delivery_cnt, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_middle, c_data)
                values (:c_w_id, :c_d_id, :c_id, :c_discount, :c_credit, :c_last, :c_first, :c_credit_lim, :c_balance, :c_ytd_payment, :c_payment_cnt, :c_delivery_cnt, :c_street_1, :c_street_2, :c_city, :c_state, :c_zip, :c_phone, :c_middle, :c_data)""".formatted(
                tables.customer());
        this.countHistoryCustomerWarehouses = "select count(distinct h_c_w_id) from " + tables.history();
        this.deleteExcessiveHistories = "delete from " + tables.history() + " where h_c_w_id > :w";
        this.insertHistories = """
                insert into %s (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_amount, h_data)
                values (:h_c_id, :h_c_d_id, :h_c_w_id, :h_d_id, :h_w_id, :h_amount, :h_data)""".formatted(
                tables.history());
        this.deleteBenchmarkTimeOrders = "delete from " + tables.order() + " where o_id > :max_init_oid";
        this.countOrderWarehouses = "select count(distinct o_w_id) from " + tables.order();
        this.deleteExcessiveOrders = "delete from " + tables.order() + " where o_w_id > :w";
        this.insertOrders = """
                insert into %s (o_w_id, o_d_id, o_id, o_c_id, o_carrier_id, o_ol_cnt, o_all_local)
                values (:o_w_id, :o_d_id, :o_id, :o_c_id, :o_carrier_id, :o_ol_cnt, :o_all_local)""".formatted(
                tables.order());
        this.deleteAllNewOrders = "delete from " + tables.newOrder();
        this.insertNewOrders = "insert into " + tables.newOrder() + " (no_w_id, no_d_id, no_o_id) values (:no_w_id, :no_d_id, :no_o_id)";
        this.deleteBenchmarkTimeOrderLines = "delete from " + tables.orderLine() + " where ol_o_id > :max_init_oid";
        this.countOrderLineWarehouses = "select count(distinct ol_w_id) from " + tables.orderLine();
        this.deleteExcessiveOrderLines = "delete from " + tables.orderLine() + " where ol_w_id > :w";
        this.getOrderLineItemCounts = "select o_id, o_ol_cnt from " + tables.order() + " where o_w_id=:w and o_d_id=:d order by o_id";
        this.insertOrderLines = """
                insert into %s (ol_w_id, ol_d_id, ol_o_id, ol_number, ol_i_id, ol_delivery_d, ol_amount, ol_supply_w_id, ol_quantity, ol_dist_info)
                values (:ol_w_id, :ol_d_id, :ol_o_id, :ol_number, :ol_i_id, :ol_delivery_d, :ol_amount, :ol_supply_w_id, :ol_quantity, :ol_dist_info)""".formatted(
                tables.orderLine());
        this.checkOrderLineItemCounts = """
                with ol_sum as (select ol_w_id, ol_d_id, ol_o_id, count(*) as ol_cnt
                                from %s
                                group by ol_w_id, ol_d_id, ol_o_id)
                select count(*)=0
                from %s
                join ol_sum on ol_w_id = o_w_id and ol_d_id = o_d_id and ol_o_id = o_id
                where o_ol_cnt != ol_cnt""".formatted(tables.orderLine(), tables.order());
    }
}