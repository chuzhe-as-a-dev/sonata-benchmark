package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

public record Stock(int s_i_id, int s_w_id, int s_order_cnt, int s_remote_cnt, int s_quantity, float s_ytd,
                    String s_data, String s_dist_01, String s_dist_02, String s_dist_03, String s_dist_04,
                    String s_dist_05, String s_dist_06, String s_dist_07, String s_dist_08, String s_dist_09,
                    String s_dist_10) {
    public static Stock makeOne(int s_i_id, int s_w_id) {
        int s_quantity = Routines.randomNumber(10, 100);
        float s_ytd = 0;
        int s_order_cnt = 0;
        int s_remote_cnt = 0;
        String s_data = Routines.makeDataField();

        return new Stock(s_i_id, s_w_id, s_order_cnt, s_remote_cnt, s_quantity, s_ytd, s_data, Routines.randomStr(24),
                Routines.randomStr(24), Routines.randomStr(24), Routines.randomStr(24), Routines.randomStr(24),
                Routines.randomStr(24), Routines.randomStr(24), Routines.randomStr(24), Routines.randomStr(24),
                Routines.randomStr(24));
    }
}
