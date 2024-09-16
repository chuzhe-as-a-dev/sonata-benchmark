package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Customer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;

import javax.sql.DataSource;

public class EpoxyOrderStatus extends EpoxyTransaction {
    // language=GenericSQL
    public String getNewestOrder = """
            select o_id, o_carrier_id, o_entry_d
              from %s_epoxy_%%d
             where o_w_id = ?
               and o_d_id = ?
               and o_c_id = ?""".formatted(tables.order());

    // language=GenericSQL
    public String getOrderLines = """
            select ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d
              from %s_epoxy_%%d
             where ol_o_id = ?
               and ol_d_id = ?
               and ol_w_id = ?""".formatted(tables.orderLine());

    private final EpoxyCustomerFinder customerFinder;

    public EpoxyOrderStatus(Tables tables, DataSource dataSource, DbType dbType) {
        super(tables, dataSource, dbType);
        customerFinder = new EpoxyCustomerFinder(tables, dataSource);
    }

    public void run(SecondaryTxnContext secondaryTxnContext, int w_id) throws Exception {
        int d_id = Routines.randomNumber(1, Constants.DIST_PER_WH);
        Customer c = customerFinder.getCustomer(secondaryTxnContext, d_id, w_id);
        int o_id = getOrderDetails(secondaryTxnContext, w_id, d_id, c.c_id());
        getOrderLines(secondaryTxnContext, w_id, d_id, o_id);
    }

    private int getOrderDetails(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id,
            int c_id) throws Exception {
        var stmt =
                getNewestOrder.formatted(w_id) + secondaryTxnContext.getFilterClause() + "order by o_id desc limit 1";
        return (int) SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(w_id)
                .param(d_id)
                .param(c_id)
                .params(secondaryTxnContext.getFilterParams())
                .query()
                .singleRow()
                .get("o_id"));
    }

    private void getOrderLines(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id, int o_id) {
        var stmt = getOrderLines.formatted(w_id) + secondaryTxnContext.getFilterClause();
        SecondaryTxnContext.repeatUntilSuccess(() -> {
            jdbcClient.sql(stmt)
                    .param(o_id)
                    .param(d_id)
                    .param(w_id)
                    .params(secondaryTxnContext.getFilterParams())
                    .query()
                    .listOfRows();
        });

    }
}
