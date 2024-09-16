package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Customer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Order;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.exception.EpoxySnapshotIsolationAnomalyException;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import lombok.extern.slf4j.Slf4j;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;

@Slf4j
public class EpoxyDelivery extends EpoxyTransaction {
    // language=GenericSQL
    public String getOrderId = """
            select no_o_id
              from %s_epoxy_%%d
             where no_d_id = ?
               and no_w_id = ?""".formatted(tables.newOrder());

    // language=GenericSQL
    public String getCustomerId = """
            select o_c_id
              from %s_epoxy_%%d
             where o_id = ?
               and o_d_id = ?
               and o_w_id = ?""".formatted(tables.order());

    // language=GenericSQL
    public String getOrder = """
            select *
              from %s_epoxy_%%d
             where o_id = ?
               and o_d_id = ?
               and o_w_id = ?""".formatted(tables.order());

    // language=GenericSQL
    public String getOrderLines = """
            select *
              from %s_epoxy_%%d
             where ol_o_id = ?
               and ol_d_id = ?
               and ol_w_id = ?""".formatted(tables.orderLine());

    // language=GenericSQL
    public String getCustomer = """
            select *
              from %s_epoxy_%%d
             where c_w_id = ?
               and c_d_id = ?
               and c_id = ?""".formatted(tables.customer());

    public EpoxyDelivery(Tables tables, DataSource dataSource, DbType dbType) {
        super(tables, dataSource, dbType);
    }

    public void run(SecondaryTxnContext secondaryTxnContext, int warehouseId) throws Exception {
        int o_carrier_id = Routines.randomNumber(1, 10);

        for (int d_id = 1; d_id <= Constants.DIST_PER_WH; d_id++) {
            Integer no_o_id = getOrderId(secondaryTxnContext, warehouseId, d_id);
            if (no_o_id == null) {
                continue;
            }

            deleteOrder(secondaryTxnContext, warehouseId, d_id, no_o_id);

            int customerId = getCustomerId(secondaryTxnContext, warehouseId, d_id, no_o_id);

            updateCarrierId(secondaryTxnContext, warehouseId, o_carrier_id, d_id, no_o_id);
            var orderLines = updateDeliveryDate(secondaryTxnContext, warehouseId, d_id, no_o_id);
            float orderLineTotal = orderLines.stream().map(OrderLine::ol_amount).reduce(0.0F, Float::sum);

            updateBalanceAndDelivery(secondaryTxnContext, warehouseId, d_id, customerId, orderLineTotal);
        }
    }

    private Integer getOrderId(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id) throws Exception {
        var stmt = getOrderId.formatted(w_id) + secondaryTxnContext.getFilterClause() + "order by no_o_id asc limit 1";
        var id = SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(d_id)
                .param(w_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(Integer.class)
                .optional());
        if (id.isEmpty()) {
            log.warn("District has no new orders [w_id={}, d_id={}]", w_id, d_id);
        }

        return id.orElse(null);
    }

    private void deleteOrder(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id,
            int no_o_id) throws Exception {
        int result = secondaryTxnContext.delete(dbType, tables.newOrder() + "_epoxy_" + w_id,
                w_id + "|" + d_id + "|" + no_o_id);
        if (result == 0) {
            throw new EpoxySnapshotIsolationAnomalyException(
                    "A concurrent transaction has deleted the same new-order row and has already committed");
        }
    }

    private int getCustomerId(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id,
            int no_o_id) throws Exception {
        var stmt = getCustomerId.formatted(w_id) + secondaryTxnContext.getFilterClause();
        return SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(no_o_id)
                .param(d_id)
                .param(w_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(Integer.class)
                .single());
    }

    private void updateCarrierId(SecondaryTxnContext secondaryTxnContext, int w_id, int o_carrier_id, int d_id,
            int no_o_id) throws Exception {
        var stmt = getOrder.formatted(w_id) + secondaryTxnContext.getFilterClause();
        var order = SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(no_o_id)
                .param(d_id)
                .param(w_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(Order.class)
                .single());
        int result = secondaryTxnContext.upsert(dbType, tables.order() + "_epoxy_" + w_id,
                order.o_w_id() + "|" + order.o_d_id() + "|" + order.o_id(), order.o_w_id(), order.o_d_id(),
                order.o_id(), order.o_c_id(), o_carrier_id, order.o_ol_cnt(), order.o_all_local(), order.o_entry_d());
        if (result == 0) {
            String msg = String.format("Failed to update ORDER record [w_id=%d, d_id=%d, o_id=%d]", w_id, d_id,
                    no_o_id);
            throw new RuntimeException(msg);
        }
    }

    private List<OrderLine> updateDeliveryDate(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id,
            int no_o_id) throws Exception {
        var stmt = getOrderLines.formatted(w_id) + secondaryTxnContext.getFilterClause();
        var orderLines = SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(no_o_id)
                .param(d_id)
                .param(w_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(OrderLine.class)
                .list());
        for (OrderLine orderLine : orderLines) {
            String id = orderLine.ol_w_id() + "|" + orderLine.ol_d_id() + "|" + orderLine.ol_o_id() + "|" +
                        orderLine.ol_number();
            int result = secondaryTxnContext.upsert(dbType, tables.orderLine() + "_epoxy_" + w_id, id,
                    orderLine.ol_w_id(), orderLine.ol_d_id(), orderLine.ol_o_id(), orderLine.ol_number(),
                    orderLine.ol_i_id(), new Timestamp(System.currentTimeMillis()), orderLine.ol_amount(),
                    orderLine.ol_supply_w_id(), orderLine.ol_quantity(), orderLine.ol_dist_info());
            if (result == 0) {
                String msg = String.format("Failed to update ORDER_LINE records [w_id=%d, d_id=%d, o_id=%d]", w_id,
                        d_id, no_o_id);
                throw new RuntimeException(msg);
            }
        }

        return orderLines;
    }

    private void updateBalanceAndDelivery(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id, int c_id,
            float orderLineTotal) throws Exception {
        var stmt = getCustomer.formatted(w_id) + secondaryTxnContext.getFilterClause();
        Customer c = SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(w_id)
                .param(d_id)
                .param(c_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(Customer.class)
                .single());
        int result = secondaryTxnContext.upsert(dbType, tables.customer() + "_epoxy_" + w_id,
                c.c_w_id() + "|" + c.c_d_id() + "|" + c.c_id(), c.c_w_id(), c.c_d_id(), c.c_id(), c.c_discount(),
                c.c_credit(), c.c_last(), c.c_first(), c.c_credit_lim(),
                BigDecimal.valueOf(c.c_balance() + orderLineTotal), c.c_ytd_payment(), c.c_payment_cnt(),
                c.c_delivery_cnt() + 1, c.c_street_1(), c.c_street_2(), c.c_city(), c.c_state(), c.c_zip(), c.c_phone(),
                c.c_since(), c.c_middle(), c.c_data());
        if (result == 0) {
            throw new EpoxySnapshotIsolationAnomalyException(
                    "A concurrent transaction has updated the same customer row and has already committed");
        }
    }
}
