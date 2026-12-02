package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus.Input;

import javax.sql.DataSource;

public class JdbcOrderStatus extends Transaction {
    private final JdbcCustomerFinder customerFinder;
    // language=GenericSQL
    public String getNewestOrder = """
            select o_id, o_carrier_id, o_entry_d
              from %s
             where o_w_id = :o_w_id
               and o_d_id = :o_d_id
               and o_c_id = :o_c_id
             order by o_id desc limit 1""";
    // language=GenericSQL
    public String getOrderLines = """
            select ol_i_id, ol_supply_w_id, ol_quantity, ol_amount, ol_delivery_d
              from %s
             where ol_o_id = :ol_o_id
               and ol_d_id = :ol_d_id
               and ol_w_id = :ol_w_id""";

    public JdbcOrderStatus(Tables tables, DataSource dataSource) {
        super(tables, dataSource);
        customerFinder = new JdbcCustomerFinder(tables, dataSource);
    }

    public void run(Input input) {
        int w_id = input.warehouseId();
        int d_id = input.districtId();
        JdbcCustomerFinder.Customer c = customerFinder.getCustomer(d_id, w_id, input.customer());
        int o_id = getOrderDetails(w_id, d_id, c.c_id);
        getOrderLines(w_id, d_id, o_id);
    }

    private int getOrderDetails(int w_id, int d_id, int c_id) {
        var row = jdbcClient.sql(getNewestOrder.formatted(tables.order(w_id)))
                .param("o_w_id", w_id)
                .param("o_d_id", d_id)
                .param("o_c_id", c_id)
                .query()
                .singleRow();
        return (int) row.get("o_id");
    }

    private void getOrderLines(int w_id, int d_id, int o_id) {
        jdbcClient.sql(getOrderLines.formatted(tables.orderLine(w_id)))
                .param("ol_o_id", o_id)
                .param("ol_d_id", d_id)
                .param("ol_w_id", w_id)
                .query()
                .listOfRows();
    }

}
