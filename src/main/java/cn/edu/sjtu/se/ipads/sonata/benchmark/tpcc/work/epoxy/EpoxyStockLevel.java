package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;

import javax.sql.DataSource;

public class EpoxyStockLevel extends EpoxyTransaction {
    public record Input(int warehouseId, int lowerDistrictId, int upperDistrictId) {
    }

    // language=GenericSQL
    public String getDistOrderId = """
            select d_next_o_id
              from %s_epoxy_%%d
             where d_w_id = ?
               and d_id = ?""".formatted(tables.district());

    // language=GenericSQL
    public String getOrderLines = """
            select distinct ol_i_id
              from %s_epoxy_%%d
             where ol_w_id = ?
               and ol_d_id = ?
               and ol_o_id < ?
               and ol_o_id >= ?""".formatted(tables.orderLine());

    // language=GenericSQL
    public String getStockCount = """
            select count(*) as stock_count
              from %s_epoxy_%%d
             where s_w_id = ?
               and s_quantity < ?""".formatted(tables.stock());

    public EpoxyStockLevel(Tables tables, DataSource dataSource, DbType dbType) {
        super(tables, dataSource, dbType);
    }

    public void run(SecondaryTxnContext secondaryTxnContext, Input input) throws Exception {
        int warehouseId = input.warehouseId;
        int lowerDistrictId = input.lowerDistrictId;
        int upperDistrictId = input.upperDistrictId;

        int threshold = Routines.randomNumber(10, 20);
        int d_id = Routines.randomNumber(lowerDistrictId, upperDistrictId);

        int o_id = getOrderId(secondaryTxnContext, warehouseId, d_id);
        getStockCount(secondaryTxnContext, warehouseId, threshold, d_id, o_id);
    }

    private int getOrderId(SecondaryTxnContext secondaryTxnContext, int w_id, int d_id) throws Exception {
        var stmt = getDistOrderId.formatted(w_id) + secondaryTxnContext.getFilterClause();
        return SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(w_id)
                .param(d_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(Integer.class)
                .single());
    }

    private void getStockCount(SecondaryTxnContext secondaryTxnContext, int w_id, int threshold, int d_id,
            int o_id) throws Exception {
        var stmt_1 = getOrderLines.formatted(w_id) + secondaryTxnContext.getFilterClause();
        var itemIds = SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt_1)
                .param(w_id)
                .param(d_id)
                .param(o_id)
                .param(o_id - 20)
                .params(secondaryTxnContext.getFilterParams())
                .query(Integer.class)
                .list());
        if (itemIds.isEmpty()) {
            throw new RuntimeException("Stock level gets no item ID");
        }

        var stmt_2 = getStockCount.formatted(w_id) + " and s_i_id in (" + "?,".repeat(itemIds.size() - 1) + "?) " +
                     secondaryTxnContext.getFilterClause();
        SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt_2)
                .param(w_id)
                .param(threshold)
                .params(itemIds)
                .params(secondaryTxnContext.getFilterParams())
                .query()
                .singleRow());
    }
}
