package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;

import java.sql.Timestamp;

public record Order(int o_id, int o_w_id, int o_d_id, int o_c_id, Integer o_carrier_id, int o_ol_cnt, int o_all_local,
                    Timestamp o_entry_d) {
    public static Order makeOne(int o_id, int o_w_id, int o_d_id, int o_c_id) {
        // o_carrier_id is set *only* for orders with ids < 2101 [4.3.3.1]
        Integer o_carrier_id;
        if (o_id < Constants.FIRST_UNPROCESSED_O_ID) {
            o_carrier_id = Routines.randomNumber(1, 10);
        } else {
            o_carrier_id = null;
        }
        int o_ol_cnt = Routines.getRandomCount(o_w_id, o_c_id, o_d_id);
        int o_all_local = 1;

        return new Order(o_id,
                o_w_id,
                o_d_id,
                o_c_id,
                o_carrier_id,
                o_ol_cnt,
                o_all_local,
                new Timestamp(System.currentTimeMillis()));
    }
}
