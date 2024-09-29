package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants.*;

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
        return "update %s set w_ytd = %f".formatted(tables.warehouse(wId), INITIAL_WH_YTD);
    }

    public final String restoreStocks(int wId) {
        //language=GenericSQL
        return """
                update %s
                   set s_ytd=0, s_order_cnt=0, s_remote_cnt=0
                 where s_ytd!=0 or s_order_cnt!=0 or s_remote_cnt!=0""".formatted(tables.stock(wId));
    }

    public final String restoreDistricts(int wId) {
        //language=GenericSQL
        return "update %s set d_ytd=%f".formatted(tables.district(wId), INITIAL_DIST_YTD);
    }

    public final String restoreCustomers(int wId) {
        //language=GenericSQL
        return """
                update %s
                   set c_balance=%f, c_ytd_payment=%f, c_payment_cnt=%d
                 where c_balance!=%f or c_ytd_payment!=%f or c_payment_cnt!=%d""".formatted(tables.customer(wId),
                INITIAL_CUST_BALANCE, INITIAL_CUST_YTD, INITIAL_CUST_PAY_CNT, INITIAL_CUST_BALANCE, INITIAL_CUST_YTD,
                INITIAL_CUST_PAY_CNT);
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
