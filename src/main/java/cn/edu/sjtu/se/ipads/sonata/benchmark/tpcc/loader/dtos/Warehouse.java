package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

import java.util.Objects;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants.INITIAL_WH_YTD;

public class Warehouse {
    private final int w_id;
    private final float w_ytd;
    private final double w_tax;
    private final String w_name;
    private final String w_street_1;
    private final String w_street_2;
    private final String w_city;
    private final String w_state;
    private final String w_zip;

    public Warehouse(int w_id, float w_ytd, double w_tax, String w_name, String w_street_1, String w_street_2,
            String w_city, String w_state, String w_zip) {
        this.w_id = w_id;
        this.w_ytd = w_ytd;
        this.w_tax = w_tax;
        this.w_name = w_name;
        this.w_street_1 = w_street_1;
        this.w_street_2 = w_street_2;
        this.w_city = w_city;
        this.w_state = w_state;
        this.w_zip = w_zip;
    }

    static public Warehouse.Epoxied makeOne(int w_id) {
        // random within [0.0000 ... 0.2000]
        double w_tax = (Routines.randomNumber(0, 2000)) / 10000.0;
        String w_name = Routines.randomStr(Routines.randomNumber(6, 10));
        String w_street_1 = Routines.randomStr(Routines.randomNumber(10, 20));
        String w_street_2 = Routines.randomStr(Routines.randomNumber(10, 20));
        String w_city = Routines.randomStr(Routines.randomNumber(10, 20));
        String w_state = Routines.randomStr(3).toUpperCase();
        String w_zip = "123456789";

        return new Warehouse.Epoxied(w_id, INITIAL_WH_YTD, w_tax, w_name, w_street_1, w_street_2, w_city, w_state,
                w_zip);
    }

    public int w_id() {
        return w_id;
    }

    public float w_ytd() {
        return w_ytd;
    }

    public double w_tax() {
        return w_tax;
    }

    public String w_name() {
        return w_name;
    }

    public String w_street_1() {
        return w_street_1;
    }

    public String w_street_2() {
        return w_street_2;
    }

    public String w_city() {
        return w_city;
    }

    public String w_state() {
        return w_state;
    }

    public String w_zip() {
        return w_zip;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (Warehouse) obj;
        return this.w_id == that.w_id && Float.floatToIntBits(this.w_ytd) == Float.floatToIntBits(that.w_ytd) &&
               Double.doubleToLongBits(this.w_tax) == Double.doubleToLongBits(that.w_tax) &&
               Objects.equals(this.w_name, that.w_name) && Objects.equals(this.w_street_1, that.w_street_1) &&
               Objects.equals(this.w_street_2, that.w_street_2) && Objects.equals(this.w_city, that.w_city) &&
               Objects.equals(this.w_state, that.w_state) && Objects.equals(this.w_zip, that.w_zip);
    }

    @Override
    public int hashCode() {
        return Objects.hash(w_id, w_ytd, w_tax, w_name, w_street_1, w_street_2, w_city, w_state, w_zip);
    }

    @Override
    public String toString() {
        return "Warehouse[" + "w_id=" + w_id + ", " + "w_ytd=" + w_ytd + ", " + "w_tax=" + w_tax + ", " + "w_name=" +
               w_name + ", " + "w_street_1=" + w_street_1 + ", " + "w_street_2=" + w_street_2 + ", " + "w_city=" +
               w_city + ", " + "w_state=" + w_state + ", " + "w_zip=" + w_zip + ']';
    }

    public static class Epoxied extends Warehouse {
        private final String __apiaryID__;
        private final long __beginVersion__ = 0;
        private final long __endVersion__ = Long.MAX_VALUE;

        public Epoxied(int w_id, float w_ytd, double w_tax, String w_name, String w_street_1, String w_street_2,
                String w_city, String w_state, String w_zip) {
            super(w_id, w_ytd, w_tax, w_name, w_street_1, w_street_2, w_city, w_state, w_zip);
            __apiaryID__ = String.valueOf(w_id);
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
