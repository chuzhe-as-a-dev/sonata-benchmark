package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Customer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus;

import javax.sql.DataSource;

public class EpoxyOrderStatus extends EpoxyTransaction {
    private final EpoxyCustomerFinder customerFinder;
    // language=GenericSQL
    public String getNewestOrder = """
            select o_id, o_carrier_id, o_entry_d
              from %s
             where o_w_id = ?
               and o_d_id = ?
               and o_c_id = ?""";
    // language=GenericSQL
    public String getOrderLines = """
            select ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d
              from %s
             where ol_o_id = ?
               and ol_d_id = ?
               and ol_w_id = ?""";

    public EpoxyOrderStatus(Tables tables, DataSource dataSource, DbType dbType) {
        super(tables, dataSource, dbType);
        customerFinder = new EpoxyCustomerFinder(tables, dataSource);
    }

    public void run(SecondaryTxnContext secondaryTxnContext, OrderStatus.Input input) throws Exception {
        int w_id = input.warehouseId();
        int d_id = input.districtId();
        Customer c = customerFinder.getCustomer(secondaryTxnContext, d_id, w_id, input.customer());
        int o_id = getOrderDetails(secondaryTxnContext, w_id, d_id, c.c_id());
        getOrderLines(secondaryTxnContext, w_id, d_id, o_id);
    }

    private int getOrderDetails(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id,
            int c_id) {
        var stmt = getNewestOrder.formatted(tables.order(w_id)) + secondaryTxnContext.getFilterClause() +
                   "order by o_id desc limit 1";
        return (int) jdbcClient.sql(stmt)
                .param(w_id)
                .param(d_id)
                .param(c_id)
                .params(secondaryTxnContext.getFilterParams())
                .query()
                .singleRow()
                .get("o_id");
    }

    private void getOrderLines(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id, int o_id) {
        var stmt = getOrderLines.formatted(tables.orderLine(w_id)) + secondaryTxnContext.getFilterClause();
        jdbcClient.sql(stmt)
                .param(o_id)
                .param(d_id)
                .param(w_id)
                .params(secondaryTxnContext.getFilterParams())
                .query()
                .listOfRows();
    }
}
