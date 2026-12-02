package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table;

import org.springframework.stereotype.Component;

@Component
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
public class MysqlEpoxyTables implements Tables {
    static private final String ITEM = "tpcc_item_epoxy";
    static private final String WAREHOUSE = "tpcc_warehouse_epoxy";
    static private final String STOCK = "tpcc_stock_epoxy";
    static private final String DISTRICT = "tpcc_district_epoxy";
    static private final String CUSTOMER = "tpcc_customer_epoxy";
    static private final String HISTORY = "tpcc_history_epoxy";
    static private final String ORDER = "tpcc_order_epoxy";
    static private final String NEW_ORDER = "tpcc_new_order_epoxy";
    static private final String ORDER_LINE = "tpcc_order_line_epoxy";

    @Override
    public String item(int wId) {
        return ITEM + "_" + wId;
    }

    @Override
    public String warehouse(int wId) {
        return WAREHOUSE + "_" + wId;
    }

    @Override
    public String stock(int wId) {
        return STOCK + "_" + wId;
    }

    @Override
    public String district(int wId) {
        return DISTRICT + "_" + wId;
    }

    @Override
    public String customer(int wId) {
        return CUSTOMER + "_" + wId;
    }

    @Override
    public String history(int wId) {
        return HISTORY + "_" + wId;
    }

    @Override
    public String order(int wId) {
        return ORDER + "_" + wId;
    }

    @Override
    public String newOrder(int wId) {
        return NEW_ORDER + "_" + wId;
    }

    @Override
    public String orderLine(int wId) {
        return ORDER_LINE + "_" + wId;
    }
}
