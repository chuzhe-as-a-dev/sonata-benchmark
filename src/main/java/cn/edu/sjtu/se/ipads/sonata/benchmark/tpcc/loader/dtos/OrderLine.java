package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

import java.sql.Timestamp;

public record OrderLine(int ol_o_id, int ol_d_id, int ol_w_id, int ol_number, int ol_i_id, int ol_supply_w_id,
                        int ol_quantity, Timestamp ol_delivery_d, float ol_amount, String ol_dist_info) {
    public static OrderLine makeOne(int ol_o_id, int ol_d_id, int ol_w_id, int ol_number) {
        var ol_i_id = Routines.randomNumber(1, Constants.ITEM_COUNT);
        Timestamp ol_delivery_d;
        float ol_amount;
        if (ol_o_id < Constants.FIRST_UNPROCESSED_O_ID) {
            ol_delivery_d = new Timestamp(System.currentTimeMillis());
            ol_amount = 0;
        } else {
            ol_delivery_d = null;
            // random within [0.01 ... 9,999.99]
            ol_amount = (float) (Routines.randomNumber(1, 999999) / 100.0);
        }
        var ol_quantity = 5;
        var ol_dist_info = Routines.randomStr(24);

        return new OrderLine(ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_w_id, // ol_supply_w_id
                ol_quantity, ol_delivery_d, ol_amount, ol_dist_info);
    }
}
