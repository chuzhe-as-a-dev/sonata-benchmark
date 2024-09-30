package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;

public abstract class Dml {
    protected final Tables tables;

    public Dml(Tables tables) {
        this.tables = tables;
    }

    public final String dropTable(String table) {
        //language=GenericSQL
        return "drop table if exists " + table;
    }

    public final String countTable(String table, String pk) {
        //language=GenericSQL
        return "select count(*) from (select count(*) from %s group by %s) as deduped".formatted(table, pk);
    }

    public final String restoreWarehouses(int wId) {
        //language=GenericSQL
        return "update %s set w_ytd = :init_ytd where w_ytd != :init_ytd".formatted(tables.warehouse(wId));
    }

    public final String restoreStocks(int wId) {
        //language=GenericSQL
        return """
                update %s
                   set s_ytd =:init_ytd,   s_order_cnt =:init_cnt,   s_remote_cnt =:init_cnt
                 where s_ytd!=:init_ytd or s_order_cnt!=:init_cnt or s_remote_cnt!=:init_cnt""".formatted(
                tables.stock(wId));
    }

    public final String restoreDistricts(int wId) {
        //language=GenericSQL
        return "update %s set d_ytd=:init_ytd where d_ytd!=:init_ytd".formatted(tables.district(wId));
    }

    public final String restoreCustomers(int wId) {
        //language=GenericSQL
        return """
                update %s
                   set c_balance =:init_bal,   c_ytd_payment =:init_ytd,   c_payment_cnt =:init_cnt
                 where c_balance!=:init_bal or c_ytd_payment!=:init_ytd or c_payment_cnt!=:init_cnt""".formatted(
                tables.customer(wId));
    }

    public final String checkAnyNewOrderChanged(int wId) {
        // language=GenericSQL
        return "select min(no_o_id) != :min or max(no_o_id) != :max from %s".formatted(tables.newOrder(wId));
    }

    public abstract String insertWarehouseOneItems();

    public abstract String insertOtherWarehouseItems(int wId);

    public abstract String insertWarehouses(int wId);

    public abstract String insertStocks(int wId);

    public abstract String insertDistricts(int wId);

    public abstract String resetDistrictOrderId(int wId);

    public abstract String insertCustomers(int wId);

    public abstract String insertHistories(int wId);

    public abstract String deleteBenchmarkTimeOrders(int wId);

    public abstract String insertOrders(int wId);

    public abstract String deleteAllNewOrders(int wId);

    public abstract String insertNewOrders(int wId);

    public abstract String deleteBenchmarkTimeOrderLines(int wId);

    public abstract String getOrderLineItemCounts(int wId);

    public abstract String insertOrderLines(int wId);

    public abstract String checkOrderLineItemCounts(int wId);

    public abstract String deleteExcessiveHistories(int wId);
}
