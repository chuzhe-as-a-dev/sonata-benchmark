package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;

public record District(int d_id, int d_w_id, int d_next_o_id, float d_ytd, float d_tax, String d_name,
                       String d_street_1, String d_street_2, String d_city, String d_state, String d_zip) {
    public static District makeOne(int d_id, int d_w_id) {
        int d_ytd = 30000;

        // random within [0.0000 ... 0.2000]
        float d_tax = (float) ((Routines.randomNumber(0, 2000)) / 10000.0);

        int d_next_o_id = Constants.CUST_PER_DIST + 1;
        String d_name = Routines.randomStr(Routines.randomNumber(6, 10));
        String d_street_1 = Routines.randomStr(Routines.randomNumber(10, 20));
        String d_street_2 = Routines.randomStr(Routines.randomNumber(10, 20));
        String d_city = Routines.randomStr(Routines.randomNumber(10, 20));
        String d_state = Routines.randomStr(3).toUpperCase();
        String d_zip = "123456789";

        return new District(d_id,
                d_w_id,
                d_next_o_id,
                d_ytd,
                d_tax,
                d_name,
                d_street_1,
                d_street_2,
                d_city,
                d_state,
                d_zip);
    }
}
