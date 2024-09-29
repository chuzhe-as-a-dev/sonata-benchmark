package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

import java.sql.Timestamp;
import java.util.Objects;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants.*;

public class Customer {
    private final int c_id;
    private final int c_d_id;
    private final int c_w_id;
    private final int c_payment_cnt;
    private final int c_delivery_cnt;
    private final Timestamp c_since;
    private final float c_discount;
    private final float c_credit_lim;
    private final float c_balance;
    private final float c_ytd_payment;
    private final String c_credit;
    private final String c_last;
    private final String c_first;
    private final String c_street_1;
    private final String c_street_2;
    private final String c_city;
    private final String c_state;
    private final String c_zip;
    private final String c_phone;
    private final String c_middle;
    private final String c_data;

    public Customer(int c_id, int c_d_id, int c_w_id, int c_payment_cnt, int c_delivery_cnt, Timestamp c_since,
            float c_discount, float c_credit_lim, float c_balance, float c_ytd_payment, String c_credit, String c_last,
            String c_first, String c_street_1, String c_street_2, String c_city, String c_state, String c_zip,
            String c_phone, String c_middle, String c_data) {
        this.c_id = c_id;
        this.c_d_id = c_d_id;
        this.c_w_id = c_w_id;
        this.c_payment_cnt = c_payment_cnt;
        this.c_delivery_cnt = c_delivery_cnt;
        this.c_since = c_since;
        this.c_discount = c_discount;
        this.c_credit_lim = c_credit_lim;
        this.c_balance = c_balance;
        this.c_ytd_payment = c_ytd_payment;
        this.c_credit = c_credit;
        this.c_last = c_last;
        this.c_first = c_first;
        this.c_street_1 = c_street_1;
        this.c_street_2 = c_street_2;
        this.c_city = c_city;
        this.c_state = c_state;
        this.c_zip = c_zip;
        this.c_phone = c_phone;
        this.c_middle = c_middle;
        this.c_data = c_data;
    }

    public static Customer.Epoxied makeOne(int c_id, int c_d_id, int c_w_id) {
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

        return new Customer.Epoxied(c_id, c_d_id, c_w_id, INITIAL_CUST_PAY_CNT, c_delivery_cnt,
                new Timestamp(System.currentTimeMillis()), c_discount, c_credit_lim, INITIAL_CUST_BALANCE,
                INITIAL_CUST_YTD, c_credit,
                c_last, c_first, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone, c_middle, c_data);
    }

    public int c_id() {
        return c_id;
    }

    public int c_d_id() {
        return c_d_id;
    }

    public int c_w_id() {
        return c_w_id;
    }

    public int c_payment_cnt() {
        return c_payment_cnt;
    }

    public int c_delivery_cnt() {
        return c_delivery_cnt;
    }

    public Timestamp c_since() {
        return c_since;
    }

    public float c_discount() {
        return c_discount;
    }

    public float c_credit_lim() {
        return c_credit_lim;
    }

    public float c_balance() {
        return c_balance;
    }

    public float c_ytd_payment() {
        return c_ytd_payment;
    }

    public String c_credit() {
        return c_credit;
    }

    public String c_last() {
        return c_last;
    }

    public String c_first() {
        return c_first;
    }

    public String c_street_1() {
        return c_street_1;
    }

    public String c_street_2() {
        return c_street_2;
    }

    public String c_city() {
        return c_city;
    }

    public String c_state() {
        return c_state;
    }

    public String c_zip() {
        return c_zip;
    }

    public String c_phone() {
        return c_phone;
    }

    public String c_middle() {
        return c_middle;
    }

    public String c_data() {
        return c_data;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (Customer) obj;
        return this.c_id == that.c_id && this.c_d_id == that.c_d_id && this.c_w_id == that.c_w_id &&
               this.c_payment_cnt == that.c_payment_cnt && this.c_delivery_cnt == that.c_delivery_cnt &&
               Objects.equals(this.c_since, that.c_since) &&
               Float.floatToIntBits(this.c_discount) == Float.floatToIntBits(that.c_discount) &&
               Float.floatToIntBits(this.c_credit_lim) == Float.floatToIntBits(that.c_credit_lim) &&
               Float.floatToIntBits(this.c_balance) == Float.floatToIntBits(that.c_balance) &&
               Float.floatToIntBits(this.c_ytd_payment) == Float.floatToIntBits(that.c_ytd_payment) &&
               Objects.equals(this.c_credit, that.c_credit) && Objects.equals(this.c_last, that.c_last) &&
               Objects.equals(this.c_first, that.c_first) && Objects.equals(this.c_street_1, that.c_street_1) &&
               Objects.equals(this.c_street_2, that.c_street_2) && Objects.equals(this.c_city, that.c_city) &&
               Objects.equals(this.c_state, that.c_state) && Objects.equals(this.c_zip, that.c_zip) &&
               Objects.equals(this.c_phone, that.c_phone) && Objects.equals(this.c_middle, that.c_middle) &&
               Objects.equals(this.c_data, that.c_data);
    }

    @Override
    public int hashCode() {
        return Objects.hash(c_id, c_d_id, c_w_id, c_payment_cnt, c_delivery_cnt, c_since, c_discount, c_credit_lim,
                c_balance, c_ytd_payment, c_credit, c_last, c_first, c_street_1, c_street_2, c_city, c_state, c_zip,
                c_phone, c_middle, c_data);
    }

    @Override
    public String toString() {
        return "Customer[" + "c_id=" + c_id + ", " + "c_d_id=" + c_d_id + ", " + "c_w_id=" + c_w_id + ", " +
               "c_payment_cnt=" + c_payment_cnt + ", " + "c_delivery_cnt=" + c_delivery_cnt + ", " + "c_since=" +
               c_since + ", " + "c_discount=" + c_discount + ", " + "c_credit_lim=" + c_credit_lim + ", " +
               "c_balance=" + c_balance + ", " + "c_ytd_payment=" + c_ytd_payment + ", " + "c_credit=" + c_credit +
               ", " + "c_last=" + c_last + ", " + "c_first=" + c_first + ", " + "c_street_1=" + c_street_1 + ", " +
               "c_street_2=" + c_street_2 + ", " + "c_city=" + c_city + ", " + "c_state=" + c_state + ", " + "c_zip=" +
               c_zip + ", " + "c_phone=" + c_phone + ", " + "c_middle=" + c_middle + ", " + "c_data=" + c_data + ']';
    }

    public static class Epoxied extends Customer {
        private final String __apiaryID__;
        private final long __beginVersion__ = 0;
        private final long __endVersion__ = Long.MAX_VALUE;

        public Epoxied(int c_id, int c_d_id, int c_w_id, int c_payment_cnt, int c_delivery_cnt, Timestamp c_since,
                float c_discount, float c_credit_lim, float c_balance, float c_ytd_payment, String c_credit,
                String c_last, String c_first, String c_street_1, String c_street_2, String c_city, String c_state,
                String c_zip, String c_phone, String c_middle, String c_data) {
            super(c_id, c_d_id, c_w_id, c_payment_cnt, c_delivery_cnt, c_since, c_discount, c_credit_lim, c_balance,
                    c_ytd_payment, c_credit, c_last, c_first, c_street_1, c_street_2, c_city, c_state, c_zip, c_phone,
                    c_middle, c_data);
            __apiaryID__ = c_w_id + "|" + c_d_id + "|" + c_id;
        }


        public String __apiaryID__() {
            return __apiaryID__;
        }

        public long __beginVersion__() {
            return __beginVersion__;
        }

        public long __endVersion__() {
            return __endVersion__;
        }

    }

}
