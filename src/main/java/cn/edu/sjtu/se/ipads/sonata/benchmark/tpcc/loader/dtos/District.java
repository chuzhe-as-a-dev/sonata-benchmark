package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

import java.util.Objects;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants.INITIAL_DIST_YTD;

public class District {
    private final int d_id;
    private final int d_w_id;
    private final int d_next_o_id;
    private final float d_ytd;
    private final float d_tax;
    private final String d_name;
    private final String d_street_1;
    private final String d_street_2;
    private final String d_city;
    private final String d_state;
    private final String d_zip;

    public District(int d_id, int d_w_id, int d_next_o_id, float d_ytd, float d_tax, String d_name, String d_street_1,
            String d_street_2, String d_city, String d_state, String d_zip) {
        this.d_id = d_id;
        this.d_w_id = d_w_id;
        this.d_next_o_id = d_next_o_id;
        this.d_ytd = d_ytd;
        this.d_tax = d_tax;
        this.d_name = d_name;
        this.d_street_1 = d_street_1;
        this.d_street_2 = d_street_2;
        this.d_city = d_city;
        this.d_state = d_state;
        this.d_zip = d_zip;
    }

    public static District.Epoxied makeOne(int d_id, int d_w_id) {

        // random within [0.0000 ... 0.2000]
        float d_tax = (float) ((Routines.randomNumber(0, 2000)) / 10000.0);

        int d_next_o_id = Constants.CUST_PER_DIST + 1;
        String d_name = Routines.randomStr(Routines.randomNumber(6, 10));
        String d_street_1 = Routines.randomStr(Routines.randomNumber(10, 20));
        String d_street_2 = Routines.randomStr(Routines.randomNumber(10, 20));
        String d_city = Routines.randomStr(Routines.randomNumber(10, 20));
        String d_state = Routines.randomStr(3).toUpperCase();
        String d_zip = "123456789";

        return new District.Epoxied(d_id, d_w_id, d_next_o_id, INITIAL_DIST_YTD, d_tax, d_name, d_street_1, d_street_2,
                d_city,
                d_state, d_zip);
    }

    public int d_id() {
        return d_id;
    }

    public int d_w_id() {
        return d_w_id;
    }

    public int d_next_o_id() {
        return d_next_o_id;
    }

    public float d_ytd() {
        return d_ytd;
    }

    public float d_tax() {
        return d_tax;
    }

    public String d_name() {
        return d_name;
    }

    public String d_street_1() {
        return d_street_1;
    }

    public String d_street_2() {
        return d_street_2;
    }

    public String d_city() {
        return d_city;
    }

    public String d_state() {
        return d_state;
    }

    public String d_zip() {
        return d_zip;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (District) obj;
        return this.d_id == that.d_id && this.d_w_id == that.d_w_id && this.d_next_o_id == that.d_next_o_id &&
               Float.floatToIntBits(this.d_ytd) == Float.floatToIntBits(that.d_ytd) &&
               Float.floatToIntBits(this.d_tax) == Float.floatToIntBits(that.d_tax) &&
               Objects.equals(this.d_name, that.d_name) && Objects.equals(this.d_street_1, that.d_street_1) &&
               Objects.equals(this.d_street_2, that.d_street_2) && Objects.equals(this.d_city, that.d_city) &&
               Objects.equals(this.d_state, that.d_state) && Objects.equals(this.d_zip, that.d_zip);
    }

    @Override
    public int hashCode() {
        return Objects.hash(d_id, d_w_id, d_next_o_id, d_ytd, d_tax, d_name, d_street_1, d_street_2, d_city, d_state,
                d_zip);
    }

    @Override
    public String toString() {
        return "District[" + "d_id=" + d_id + ", " + "d_w_id=" + d_w_id + ", " + "d_next_o_id=" + d_next_o_id + ", " +
               "d_ytd=" + d_ytd + ", " + "d_tax=" + d_tax + ", " + "d_name=" + d_name + ", " + "d_street_1=" +
               d_street_1 + ", " + "d_street_2=" + d_street_2 + ", " + "d_city=" + d_city + ", " + "d_state=" +
               d_state + ", " + "d_zip=" + d_zip + ']';
    }

    public static class Epoxied extends District {
        private final String __apiaryID__;
        private final long __beginVersion__ = 0;
        private final long __endVersion__ = Long.MAX_VALUE;

        public Epoxied(int d_id, int d_w_id, int d_next_o_id, float d_ytd, float d_tax, String d_name,
                String d_street_1, String d_street_2, String d_city, String d_state, String d_zip) {
            super(d_id, d_w_id, d_next_o_id, d_ytd, d_tax, d_name, d_street_1, d_street_2, d_city, d_state, d_zip);
            __apiaryID__ = d_w_id + "|" + d_id;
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
