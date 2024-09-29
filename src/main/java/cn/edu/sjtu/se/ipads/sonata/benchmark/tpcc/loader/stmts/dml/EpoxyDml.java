package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;

public class EpoxyDml extends Dml {

    public EpoxyDml(Tables tables) {
        super(tables);
    }

    public String insertWarehouseOneItems() {
        //language=GenericSQL
        String insertWarehouseOneItems = """
                insert into %s (__apiaryID__, __beginVersion__, __endVersion__, i_id, i_name, i_price, i_data, i_im_id)
                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :i_id, :i_name, :i_price, :i_data, :i_im_id)""";
        return insertWarehouseOneItems.formatted(tables.item(1));
    }

    public String insertOtherWarehouseItems(int wId) {
        //language=GenericSQL
        String insertOtherWarehouseItems = """
                insert into %s
                select * from %s""";
        return insertOtherWarehouseItems.formatted(tables.item(wId), tables.item(1));
    }

    public String insertWarehouses(int wId) {
        //language=GenericSQL
        String insertWarehouses = """
                insert into %s (__apiaryID__, __beginVersion__, __endVersion__, w_id, w_ytd, w_tax, w_name, w_street_1, w_street_2, w_city, w_state, w_zip)
                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :w_id, :w_ytd, :w_tax, :w_name, :w_street_1, :w_street_2, :w_city, :w_state, :w_zip)""";
        return insertWarehouses.formatted(tables.warehouse(wId));
    }

    public String insertStocks(int wId) {
        //language=GenericSQL
        String insertStocks = """
                insert into %s (__apiaryID__, __beginVersion__, __endVersion__, s_w_id, s_i_id, s_quantity, s_ytd, s_order_cnt, s_remote_cnt, s_data, s_dist_01, s_dist_02, s_dist_03, s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_dist_09, s_dist_10)
                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :s_w_id, :s_i_id, :s_quantity, :s_ytd, :s_order_cnt, :s_remote_cnt, :s_data, :s_dist_01, :s_dist_02, :s_dist_03, :s_dist_04, :s_dist_05, :s_dist_06, :s_dist_07, :s_dist_08, :s_dist_09, :s_dist_10)""";
        return insertStocks.formatted(tables.stock(wId));
    }

    public String insertDistricts(int wId) {
        //language=GenericSQL
        String insertDistricts = """
                insert into %s (__apiaryID__, __beginVersion__, __endVersion__, d_w_id, d_id, d_ytd, d_tax, d_next_o_id, d_name, d_street_1, d_street_2, d_city, d_state, d_zip)
                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :d_w_id, :d_id, :d_ytd, :d_tax, :d_next_o_id, :d_name, :d_street_1, :d_street_2, :d_city, :d_state, :d_zip)""";
        return insertDistricts.formatted(tables.district(wId));
    }

    public String resetDistrictOrderId(int wId) {
        //language=GenericSQL
        String resetDistrictOrderId = """
                update %s
                   set d_next_o_id =:d_next_o_id
                 where d_next_o_id!=:d_next_o_id""";
        return resetDistrictOrderId.formatted(tables.district(wId));
    }

    public String insertCustomers(int wId) {
        //language=GenericSQL
        String insertCustomers = """
                insert into %s (__apiaryID__, __beginVersion__, __endVersion__, c_w_id, c_d_id, c_id, c_discount, c_credit, c_last, c_first, c_credit_lim, c_balance, c_ytd_payment, c_payment_cnt, c_delivery_cnt, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_middle, c_data)
                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :c_w_id, :c_d_id, :c_id, :c_discount, :c_credit, :c_last, :c_first, :c_credit_lim, :c_balance, :c_ytd_payment, :c_payment_cnt, :c_delivery_cnt, :c_street_1, :c_street_2, :c_city, :c_state, :c_zip, :c_phone, :c_middle, :c_data)""";
        return insertCustomers.formatted(tables.customer(wId));
    }

    public String insertHistories(int wId) {
        //language=GenericSQL
        String insertHistories = """
                insert into %s (__apiaryID__, __beginVersion__, __endVersion__, h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_amount, h_data)
                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :h_c_id, :h_c_d_id, :h_c_w_id, :h_d_id, :h_w_id, :h_amount, :h_data)""";
        return insertHistories.formatted(tables.history(wId));
    }

    public String deleteBenchmarkTimeOrders(int wId) {
        // language=GenericSQL
        String deleteBenchmarkTimeOrders = "delete from %s where o_id > :max_init_oid";
        return deleteBenchmarkTimeOrders.formatted(tables.order(wId));
    }

    public String insertOrders(int wId) {
        //language=GenericSQL
        String insertOrders = """
                insert into %s (__apiaryID__, __beginVersion__, __endVersion__, o_w_id, o_d_id, o_id, o_c_id, o_carrier_id, o_ol_cnt, o_all_local)
                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :o_w_id, :o_d_id, :o_id, :o_c_id, :o_carrier_id, :o_ol_cnt, :o_all_local)""";
        return insertOrders.formatted(tables.order(wId));
    }

    public String deleteAllNewOrders(int wId) {
        // language=GenericSQL
        String deleteAllNewOrders = "delete from %s";
        return deleteAllNewOrders.formatted(tables.newOrder(wId));
    }

    public String insertNewOrders(int wId) {
        // language=GenericSQL
        String insertNewOrders = """
                insert into %s (__apiaryID__, __beginVersion__, __endVersion__, no_w_id, no_d_id, no_o_id)
                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :no_w_id, :no_d_id, :no_o_id)""";
        return insertNewOrders.formatted(tables.newOrder(wId));
    }

    public String deleteBenchmarkTimeOrderLines(int wId) {
        // language=GenericSQL
        String deleteBenchmarkTimeOrderLines = "delete from %s where ol_o_id > :max_init_oid";
        return deleteBenchmarkTimeOrderLines.formatted(tables.orderLine(wId));
    }

    public String getOrderLineItemCounts(int wId) {
        // language=GenericSQL
        String getOrderLineItemCounts = """
                 select o_id, o_ol_cnt
                   from %s
                  where o_w_id=:w
                    and o_d_id=:d
                order by o_id""";
        return getOrderLineItemCounts.formatted(tables.order(wId));
    }

    public String insertOrderLines(int wId) {
        //language=GenericSQL
        String insertOrderLines = """
                insert into %s (__apiaryID__, __beginVersion__, __endVersion__, ol_w_id, ol_d_id, ol_o_id, ol_number, ol_i_id, ol_delivery_d, ol_amount, ol_supply_w_id, ol_quantity, ol_dist_info)
                values (:__apiaryID__, :__beginVersion__, :__endVersion__, :ol_w_id, :ol_d_id, :ol_o_id, :ol_number, :ol_i_id, :ol_delivery_d, :ol_amount, :ol_supply_w_id, :ol_quantity, :ol_dist_info)""";
        return insertOrderLines.formatted(tables.orderLine(wId));
    }

    public String checkOrderLineItemCounts(int wId) {
        // language=GenericSQL
        String checkOrderLineItemCounts = """
                with ol_sum as (select ol_w_id, ol_d_id, ol_o_id, count(distinct ol_number) as ol_cnt
                                from %s
                                group by ol_w_id, ol_d_id, ol_o_id)
                   select count(*)=0
                     from %s
                left join ol_sum on ol_w_id = o_w_id and ol_d_id = o_d_id and ol_o_id = o_id
                    where ol_cnt is null or o_ol_cnt != ol_cnt""";
        return checkOrderLineItemCounts.formatted(tables.orderLine(wId), tables.order(wId));
    }

    public String deleteExcessiveHistories(int wId) {
        // language=GenericSQL
        String deleteBenchmarkTimeHistories = """
                with numbered_history as
                         (select h_c_id                                                                      as cid,
                                 h_c_d_id                                                                    as cdid,
                                 h_c_w_id                                                                    as cwid,
                                 h_date                                                                      as date,
                                 row_number() over (partition by h_c_id, h_c_d_id, h_c_w_id order by h_date) as rn
                          from %s)
                delete
                from %s h
                where h_c_w_id != :home_w_id
                   or exists (select 1
                              from numbered_history n
                              where h.h_c_id = n.cid
                                and h.h_c_d_id = n.cdid
                                and h.h_c_w_id = n.cwid
                                and h.h_date = n.date
                                and n.rn > 1)""";
        return deleteBenchmarkTimeHistories.formatted(tables.history(wId), tables.history(wId));
    }
}