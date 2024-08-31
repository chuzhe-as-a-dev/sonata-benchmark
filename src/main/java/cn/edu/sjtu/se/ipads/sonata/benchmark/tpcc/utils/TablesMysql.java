package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils;

import org.springframework.stereotype.Component;

@Component
public class TablesMysql implements Tables {
    static private final String ITEM = "tpcc_item";
    static private final String WAREHOUSE = "tpcc_warehouse";
    static private final String STOCK = "tpcc_stock";
    static private final String DISTRICT = "tpcc_district";
    static private final String CUSTOMER = "tpcc_customer";
    static private final String HISTORY = "tpcc_history";
    static private final String ORDER = "tpcc_order";
    static private final String NEW_ORDER = "tpcc_new_order";
    static private final String ORDER_LINE = "tpcc_order_line";

    @Override
    public String item() {
        return ITEM;
    }

    @Override
    public String warehouse() {
        return WAREHOUSE;
    }

    @Override
    public String stock() {
        return STOCK;
    }

    @Override
    public String district() {
        return DISTRICT;
    }

    @Override
    public String customer() {
        return CUSTOMER;
    }

    @Override
    public String history() {
        return HISTORY;
    }

    @Override
    public String order() {
        return ORDER;
    }

    @Override
    public String newOrder() {
        return NEW_ORDER;
    }

    @Override
    public String orderLine() {
        return ORDER_LINE;
    }
}
