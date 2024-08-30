package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;

public record Stock(int s_i_id, int s_w_id, int s_order_cnt, int s_remote_cnt, int s_quantity, float s_ytd,
                    String s_data, String s_dist_01, String s_dist_02, String s_dist_03, String s_dist_04,
                    String s_dist_05, String s_dist_06, String s_dist_07, String s_dist_08, String s_dist_09,
                    String s_dist_10) {
    public static Stock makeOne(int s_i_id, int s_w_id) {
        int s_quantity = Routines.randomNumber(10, 100);
        float s_ytd = 0;
        int s_order_cnt = 0;
        int s_remote_cnt = 0;

        // s_data
        int randPct = Routines.randomNumber(1, 100);
        int len = Routines.randomNumber(26, 50);
        String s_data;
        if (randPct > 10) {
            // 90% of time i_data isa random string of length [26 ..  50]
            s_data = Routines.randomStr(len);
        } else {
            // 10% of time i_data has "ORIGINAL" crammed somewhere in middle
            int startORIGINAL = Routines.randomNumber(2, (len - 8));
            s_data = Routines.randomStr(startORIGINAL - 1) + "ORIGINAL" + Routines.randomStr(len - startORIGINAL - 9);
        }

        return new Stock(s_i_id,
                s_w_id,
                s_order_cnt,
                s_remote_cnt,
                s_quantity,
                s_ytd,
                s_data,
                Routines.randomStr(24),
                Routines.randomStr(24),
                Routines.randomStr(24),
                Routines.randomStr(24),
                Routines.randomStr(24),
                Routines.randomStr(24),
                Routines.randomStr(24),
                Routines.randomStr(24),
                Routines.randomStr(24),
                Routines.randomStr(24));
    }
}
