package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Tables;

import javax.sql.DataSource;

public class StockLevel extends Transaction {
    // language=GenericSQL
    public String stockGetDistOrderIdSQL = """
            select d_next_o_id
              from %s_%%d
             where d_w_id = :d_w_id
               and d_id = :d_id""".formatted(tables.district());

    // language=GenericSQL
    public String stockGetCountStockSQL = """
            select count(distinct (s_i_id)) as stock_count
              from %s_%%d, %s_%%d
             where ol_w_id = :ol_w_id
               and ol_d_id = :ol_d_id
               and ol_o_id < :ol_o_id_hi
               and ol_o_id >= :ol_o_id_lo
               and s_w_id = :s_w_id
               and s_i_id = ol_i_id
               and s_quantity < :s_quantity""".formatted(tables.orderLine(), tables.stock());

    public StockLevel(Tables tables, DataSource dataSource) {
        super(tables, dataSource);
    }

    public void run(int warehouseId, int lowerDistrictId, int upperDistrictId) {
        int threshold = Routines.randomNumber(10, 20);
        int d_id = Routines.randomNumber(lowerDistrictId, upperDistrictId);

        int o_id = getOrderId(warehouseId, d_id);
        getStockCount(warehouseId, threshold, d_id, o_id);
    }

    private int getOrderId(int w_id, int d_id) {
        return jdbcClient.sql(stockGetDistOrderIdSQL.formatted(w_id))
                .param("d_w_id", w_id)
                .param("d_id", d_id)
                .query(Integer.class)
                .single();
    }

    private void getStockCount(int w_id, int threshold, int d_id, int o_id) {
        jdbcClient.sql(stockGetCountStockSQL.formatted(w_id, w_id))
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
