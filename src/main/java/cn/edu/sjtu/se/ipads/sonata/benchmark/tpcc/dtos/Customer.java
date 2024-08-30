package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;

import java.sql.Timestamp;

public record Customer(int c_id, int c_d_id, int c_w_id, int c_payment_cnt, int c_delivery_cnt, Timestamp c_since,
                       float c_discount, float c_credit_lim, float c_balance, float c_ytd_payment, String c_credit,
                       String c_last, String c_first, String c_street_1, String c_street_2, String c_city,
                       String c_state, String c_zip, String c_phone, String c_middle, String c_data) {
    public static Customer makeOne(int c_id, int c_d_id, int c_w_id) {
        // discount is random between [0.0000 ... 0.5000]
        var c_discount = (float) (Routines.randomNumber(1, 5000) / 10000.0);

        String c_credit;
        if (Routines.randomNumber(1, 100) <= 10) {
            c_credit = "BC"; // 10% Bad Credit
        } else {
            c_credit = "GC"; // 90% Good Credit
        }
        String c_last;
        if (c_id <= 1000) {
            c_last = Routines.getLastName(c_id - 1);
        } else {
            c_last = Routines.getNonUniformRandomLastNameForLoad();
        }
        var c_first = Routines.randomStr(Routines.randomNumber(8, 16));
        var c_credit_lim = 50000;

        var c_balance = -10;
        var c_ytd_payment = 10;
        var c_payment_cnt = 1;
        var c_delivery_cnt = 0;

        var c_street_1 = Routines.randomStr(Routines.randomNumber(10, 20));
        var c_street_2 = Routines.randomStr(Routines.randomNumber(10, 20));
        var c_city = Routines.randomStr(Routines.randomNumber(10, 20));
        var c_state = Routines.randomStr(3).toUpperCase();
        // TPC-C 4.3.2.7: 4 random digits + "11111"
        var c_zip = Routines.randomNStr(4) + "11111";
        var c_phone = Routines.randomNStr(16);
        var c_middle = "OE";
        var c_data = Routines.randomStr(Routines.randomNumber(300, 500));

        return new Customer(c_id,
                c_d_id,
                c_w_id,
                c_payment_cnt,
                c_delivery_cnt,
                new Timestamp(System.currentTimeMillis()),
                c_discount,
                c_credit_lim,
                c_balance,
                c_ytd_payment,
                c_credit,
                c_last,
                c_first,
                c_street_1,
                c_street_2,
                c_city,
                c_state,
                c_zip,
                c_phone,
                c_middle,
                c_data);
    }
}
