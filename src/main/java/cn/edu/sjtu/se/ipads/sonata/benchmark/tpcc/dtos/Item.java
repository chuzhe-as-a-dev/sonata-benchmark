package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;

public record Item(int i_id, String i_name, double i_price, String i_data, int i_im_id) {
    static public Item makeOne(int i_id) {
        String i_name = Routines.randomStr(Routines.randomNumber(14, 24));
        double i_price = Routines.randomNumber(100, 10000) / 100.0;

        // i_data
        int randPct = Routines.randomNumber(1, 100);
        int len = Routines.randomNumber(26, 50);
        String i_data;
        if (randPct > 10) {
            // 90% of time i_data isa random string of length [26 .. 50]
            i_data = Routines.randomStr(len);
        } else {
            // 10% of time i_data has "ORIGINAL" crammed somewhere in middle
            int startORIGINAL = Routines.randomNumber(2, (len - 8));
            i_data = Routines.randomStr(startORIGINAL - 1) + "ORIGINAL" + Routines.randomStr(len - startORIGINAL - 9);
        }

        int i_im_id = Routines.randomNumber(1, 10000);

        return new Item(i_id, i_name, i_price, i_data, i_im_id);
    }
}
