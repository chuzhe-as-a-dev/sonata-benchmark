package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

public record Warehouse(int w_id, float w_ytd, double w_tax, String w_name, String w_street_1, String w_street_2,
                        String w_city, String w_state, String w_zip) {
    static public Warehouse makeOne(int w_id) {
        float w_ytd = 300000;

        // random within [0.0000 ... 0.2000]
        double w_tax = (Routines.randomNumber(0, 2000)) / 10000.0;
        String w_name = Routines.randomStr(Routines.randomNumber(6, 10));
        String w_street_1 = Routines.randomStr(Routines.randomNumber(10, 20));
        String w_street_2 = Routines.randomStr(Routines.randomNumber(10, 20));
        String w_city = Routines.randomStr(Routines.randomNumber(10, 20));
        String w_state = Routines.randomStr(3).toUpperCase();
        String w_zip = "123456789";

        return new Warehouse(w_id, w_ytd, w_tax, w_name, w_street_1, w_street_2, w_city, w_state, w_zip);
    }
}
