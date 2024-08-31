package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils;

import org.springframework.stereotype.Component;

@Component
public class TablesPg implements Tables {
    static private final String ITEM = "tpcc.item";
    static private final String WAREHOUSE = "tpcc.warehouse";
    static private final String STOCK = "tpcc.stock";
    static private final String DISTRICT = "tpcc.district";
    static private final String CUSTOMER = "tpcc.customer";
    static private final String HISTORY = "tpcc.history";
    static private final String ORDER = "tpcc.\"order\"";
    static private final String NEW_ORDER = "tpcc.new_order";
    static private final String ORDER_LINE = "tpcc.order_line";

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
