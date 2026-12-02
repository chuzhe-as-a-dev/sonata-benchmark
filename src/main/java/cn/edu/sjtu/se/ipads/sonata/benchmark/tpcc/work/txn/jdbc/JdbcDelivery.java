package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Delivery.Input;
import lombok.extern.slf4j.Slf4j;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;

@Slf4j
public class JdbcDelivery extends Transaction {
    // language=GenericSQL
    public String getOrderId = """
            select no_o_id
              from %s
             where no_d_id = :no_d_id
               and no_w_id = :no_w_id
             order by no_o_id asc
             limit 1""";

    // language=GenericSQL
    public String deleteNewOrder = """
            delete from %s
             where no_o_id = :no_o_id
               and no_d_id = :no_d_id
               and no_w_id = :no_w_id""";

    // language=GenericSQL
    public String getCustomerId = """
            select o_c_id
              from %s
             where o_id = :o_id
               and o_d_id = :o_d_id
               and o_w_id = :o_w_id""";

    // language=GenericSQL
    public String updateCarrierId = """
            update %s
               set o_carrier_id = :o_carrier_id
             where o_id = :o_id
               and o_d_id = :o_d_id
               and o_w_id = :o_w_id""";

    // language=GenericSQL
    public String updateDeliveryDate = """
            update %s
               set ol_delivery_d = :ol_delivery_d
             where ol_o_id = :ol_o_id
               and ol_d_id = :ol_d_id
               and ol_w_id = :ol_w_id""";

    // language=GenericSQL
    public String sumOrderAmount = """
            select sum(ol_amount) as ol_total
              from %s
             where ol_o_id = :ol_o_id
               and ol_d_id = :ol_d_id
               and ol_w_id = :ol_w_id""";

    // language=GenericSQL
    public String updateCustomerBalDeliveryCnt = """
            update %s
               set c_balance = c_balance + :amount,
                   c_delivery_cnt = c_delivery_cnt + 1
             where c_w_id = :c_w_id
               and c_d_id = :c_d_id
               and c_id = :c_id""";

    public JdbcDelivery(Tables tables, DataSource dataSource) {
        super(tables, dataSource);
    }

    public void run(Input input) {
        int warehouseId = input.warehouseId();
        int o_carrier_id = input.carrierId();

        for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
            Integer no_o_id = getOrderId(warehouseId, d_id);
            if (no_o_id == null) {
                continue;
            }

            deleteOrder(warehouseId, d_id, no_o_id);

            int customerId = getCustomerId(warehouseId, d_id, no_o_id);

            updateCarrierId(warehouseId, o_carrier_id, d_id, no_o_id);
            updateDeliveryDate(warehouseId, d_id, no_o_id);
            float orderLineTotal = getOrderLineTotal(warehouseId, d_id, no_o_id);

            updateBalanceAndDelivery(warehouseId, d_id, customerId, orderLineTotal);
        }
    }

    private Integer getOrderId(int w_id, int d_id) {
        var id = jdbcClient.sql(getOrderId.formatted(tables.newOrder(w_id)))
                .param("no_d_id", d_id)
                .param("no_w_id", w_id)
                .query(Integer.class)
                .optional();
        if (id.isEmpty()) {
            log.warn(String.format("District has no new orders [w_id=%d, d_id=%d]", w_id, d_id));
        }

        return id.orElse(null);
    }

    private void deleteOrder(int w_id, int d_id, int no_o_id) {
        int result = jdbcClient.sql(deleteNewOrder.formatted(tables.newOrder(w_id)))
                .param("no_o_id", no_o_id)
                .param("no_d_id", d_id)
                .param("no_w_id", w_id)
                .update();
        if (result != 1) {
            // This code used to run in a loop in an attempt to make this work
            // with MySQL's default weird consistency level. We just always run
            // this as SERIALIZABLE instead. I don't *think* that fixing this one
            // error makes this work with MySQL's default consistency.
            // Careful auditing would be required.
            String msg = String.format(
                    "NewOrder delete failed. Not running with SERIALIZABLE isolation? [w_id=%d, d_id=%d, no_o_id=%d]",
                    w_id, d_id, no_o_id);
            throw new RuntimeException(msg);
        }
    }

    private int getCustomerId(int w_id, int d_id, int no_o_id) {
        return jdbcClient.sql(getCustomerId.formatted(tables.order(w_id)))
                .param("o_id", no_o_id)
                .param("o_d_id", d_id)
                .param("o_w_id", w_id)
                .query(Integer.class)
                .single();
    }

    private void updateCarrierId(int w_id, int o_carrier_id, int d_id, int no_o_id) {
        int result = jdbcClient.sql(updateCarrierId.formatted(tables.order(w_id)))
                .param("o_carrier_id", o_carrier_id)
                .param("o_id", no_o_id)
                .param("o_d_id", d_id)
                .param("o_w_id", w_id)
                .update();
        if (result != 1) {
            String msg = String.format("Failed to update ORDER record [w_id=%d, d_id=%d, o_id=%d]", w_id, d_id,
                    no_o_id);
            throw new RuntimeException(msg);
        }
    }

    private void updateDeliveryDate(int w_id, int d_id, int no_o_id) {
        int result = jdbcClient.sql(updateDeliveryDate.formatted(tables.orderLine(w_id)))
                .param("ol_delivery_d", new Timestamp(System.currentTimeMillis()))
                .param("ol_o_id", no_o_id)
                .param("ol_d_id", d_id)
                .param("ol_w_id", w_id)
                .update();
        if (result == 0) {
            String msg = String.format("Failed to update ORDER_LINE records [w_id=%d, d_id=%d, o_id=%d]", w_id, d_id,
                    no_o_id);
            throw new RuntimeException(msg);
        }
    }

    private float getOrderLineTotal(int w_id, int d_id, int no_o_id) {
        return jdbcClient.sql(sumOrderAmount.formatted(tables.orderLine(w_id)))
                .param("ol_o_id", no_o_id)
                .param("ol_d_id", d_id)
                .param("ol_w_id", w_id)
                .query(Float.class)
                .single();
    }

    private void updateBalanceAndDelivery(int w_id, int d_id, int c_id, float orderLineTotal) {
        int result = jdbcClient.sql(updateCustomerBalDeliveryCnt.formatted(tables.customer(w_id)))
                .param("amount", BigDecimal.valueOf(orderLineTotal))
                .param("c_w_id", w_id)
                .param("c_d_id", d_id)
                .param("c_id", c_id)
                .update();
        if (result == 0) {
            String msg = String.format("Failed to update CUSTOMER record [W_ID=%d, D_ID=%d, C_ID=%d]", w_id, d_id,
                    c_id);
            throw new RuntimeException(msg);
        }
    }
}
