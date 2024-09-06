package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Tables;

import javax.sql.DataSource;

public class OrderStatus extends Transaction {
    // language=GenericSQL
    public String getNewestOrder = """
            select o_id, o_carrier_id, o_entry_d
              from %s_%%d
             where o_w_id = :o_w_id
               and o_d_id = :o_d_id
               and o_c_id = :o_c_id
             order by o_id desc limit 1""".formatted(tables.order());

    // language=GenericSQL
    public String getOrderLines = """
            select ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d
              from %s_%%d
             where ol_o_id = :ol_o_id
               and ol_d_id = :ol_d_id
               and ol_w_id = :ol_w_id""".formatted(tables.orderLine());

    private final CustomerFinder customerFinder;

    public OrderStatus(Tables tables, DataSource dataSource) {
        super(tables, dataSource);
        customerFinder = new CustomerFinder(tables, dataSource);
    }

    public void run(int w_id) {
        int d_id = Routines.randomNumber(1, Constants.DIST_PER_WH);
        CustomerFinder.Customer c = customerFinder.getCustomer(d_id, w_id);
        int o_id = getOrderDetails(w_id, d_id, c.c_id);
        getOrderLines(w_id, d_id, o_id);
    }

    private int getOrderDetails(int w_id, int d_id, int c_id) {
        var row = jdbcClient.sql(getNewestOrder.formatted(w_id))
                .param("o_w_id", w_id)
                .param("o_d_id", d_id)
                .param("o_c_id", c_id)
                .query()
                .singleRow();
        return (int) row.get("o_id");
    }

    private void getOrderLines(int w_id, int d_id, int o_id) {
        jdbcClient.sql(getOrderLines.formatted(w_id))
                .param("ol_o_id", o_id)
                .param("ol_d_id", d_id)
                .param("ol_w_id", w_id)
                .query()
                .listOfRows();
    }
}
