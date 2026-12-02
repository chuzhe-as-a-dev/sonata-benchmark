package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

@Component
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
@Primary
public class PgTables implements Tables {
    static private final String ITEM = "item";
    static private final String WAREHOUSE = "warehouse";
    static private final String STOCK = "stock";
    static private final String DISTRICT = "district";
    static private final String CUSTOMER = "customer";
    static private final String HISTORY = "history";
    static private final String ORDER = "order";
    static private final String NEW_ORDER = "new_order";
    static private final String ORDER_LINE = "order_line";

    public String schema() {
        return "tpcc";
    }

    public String itemStripped(int wId) {
        return ITEM + "_" + wId;
    }

    public String warehouseStripped(int wId) {
        return WAREHOUSE + "_" + wId;
    }

    public String stockStripped(int wId) {
        return STOCK + "_" + wId;
    }

    public String districtStripped(int wId) {
        return DISTRICT + "_" + wId;
    }

    public String customerStripped(int wId) {
        return CUSTOMER + "_" + wId;
    }

    public String historyStripped(int wId) {
        return HISTORY + "_" + wId;
    }

    public String orderStripped(int wId) {
        return ORDER + "_" + wId;
    }

    public String newOrderStripped(int wId) {
        return NEW_ORDER + "_" + wId;
    }

    public String orderLineStripped(int wId) {
        return ORDER_LINE + "_" + wId;
    }

    @Override
    public String item(int wId) {
        return schema() + "." + itemStripped(wId);
    }

    @Override
    public String warehouse(int wId) {
        return schema() + "." + warehouseStripped(wId);
    }

    @Override
    public String stock(int wId) {
        return schema() + "." + stockStripped(wId);
    }

    @Override
    public String district(int wId) {
        return schema() + "." + districtStripped(wId);
    }

    @Override
    public String customer(int wId) {
        return schema() + "." + customerStripped(wId);
    }

    @Override
    public String history(int wId) {
        return schema() + "." + historyStripped(wId);
    }

    @Override
    public String order(int wId) {
        return schema() + "." + orderStripped(wId);
    }

    @Override
    public String newOrder(int wId) {
        return schema() + "." + newOrderStripped(wId);
    }

    @Override
    public String orderLine(int wId) {
        return schema() + "." + orderLineStripped(wId);
    }
}
