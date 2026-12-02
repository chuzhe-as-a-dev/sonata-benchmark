package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.StockLevel.Input;

import javax.sql.DataSource;

public class JdbcStockLevel extends Transaction {
    // language=GenericSQL
    public String stockGetDistOrderIdSQL = """
            select d_next_o_id
              from %s
             where d_w_id = :d_w_id
               and d_id = :d_id""";

    // language=GenericSQL
    public String stockGetCountStockSQL = """
            select count(distinct (s_i_id)) as stock_count
              from %s, %s
             where ol_w_id = :ol_w_id
               and ol_d_id = :ol_d_id
               and ol_o_id < :ol_o_id_hi
               and ol_o_id >= :ol_o_id_lo
               and s_w_id = :s_w_id
               and s_i_id = ol_i_id
               and s_quantity < :s_quantity""";

    public JdbcStockLevel(Tables tables, DataSource dataSource) {
        super(tables, dataSource);
    }

    public void run(Input input) {
        int warehouseId = input.warehouseId();
        int threshold = input.threshold();
        int d_id = input.districtId();

        int o_id = getOrderId(warehouseId, d_id);
        getStockCount(warehouseId, threshold, d_id, o_id);
    }

    private int getOrderId(int w_id, int d_id) {
        return jdbcClient.sql(stockGetDistOrderIdSQL.formatted(tables.district(w_id)))
                .param("d_w_id", w_id)
                .param("d_id", d_id)
                .query(Integer.class)
                .single();
    }

    private void getStockCount(int w_id, int threshold, int d_id, int o_id) {
        jdbcClient.sql(stockGetCountStockSQL.formatted(tables.orderLine(w_id), tables.stock(w_id)))
                .param("ol_w_id", w_id)
                .param("ol_d_id", d_id)
                .param("ol_o_id_hi", o_id)
                .param("ol_o_id_lo", o_id - 20)
                .param("s_w_id", w_id)
                .param("s_quantity", threshold)
                .query()
                .singleRow();
    }

}
