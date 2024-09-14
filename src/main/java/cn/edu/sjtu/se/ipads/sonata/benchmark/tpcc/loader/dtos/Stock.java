package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

import java.util.Objects;

public class Stock {
    private final int s_i_id;
    private final int s_w_id;
    private final int s_order_cnt;
    private final int s_remote_cnt;
    private final int s_quantity;
    private final float s_ytd;
    private final String s_data;
    private final String s_dist_01;
    private final String s_dist_02;
    private final String s_dist_03;
    private final String s_dist_04;
    private final String s_dist_05;
    private final String s_dist_06;
    private final String s_dist_07;
    private final String s_dist_08;
    private final String s_dist_09;
    private final String s_dist_10;

    public Stock(int s_i_id, int s_w_id, int s_order_cnt, int s_remote_cnt, int s_quantity, float s_ytd, String s_data,
            String s_dist_01, String s_dist_02, String s_dist_03, String s_dist_04, String s_dist_05, String s_dist_06,
            String s_dist_07, String s_dist_08, String s_dist_09, String s_dist_10) {
        this.s_i_id = s_i_id;
        this.s_w_id = s_w_id;
        this.s_order_cnt = s_order_cnt;
        this.s_remote_cnt = s_remote_cnt;
        this.s_quantity = s_quantity;
        this.s_ytd = s_ytd;
        this.s_data = s_data;
        this.s_dist_01 = s_dist_01;
        this.s_dist_02 = s_dist_02;
        this.s_dist_03 = s_dist_03;
        this.s_dist_04 = s_dist_04;
        this.s_dist_05 = s_dist_05;
        this.s_dist_06 = s_dist_06;
        this.s_dist_07 = s_dist_07;
        this.s_dist_08 = s_dist_08;
        this.s_dist_09 = s_dist_09;
        this.s_dist_10 = s_dist_10;
    }

    public static class Epoxied extends Stock {
        private final String __apiaryID__;
        private final long __beginVersion__ = 0;
        private final long __endVersion__ = Long.MAX_VALUE;

        public Epoxied(int s_i_id, int s_w_id, int s_order_cnt, int s_remote_cnt, int s_quantity, float s_ytd,
                String s_data, String s_dist_01, String s_dist_02, String s_dist_03, String s_dist_04, String s_dist_05,
                String s_dist_06, String s_dist_07, String s_dist_08, String s_dist_09, String s_dist_10) {
            super(s_i_id, s_w_id, s_order_cnt, s_remote_cnt, s_quantity, s_ytd, s_data, s_dist_01, s_dist_02, s_dist_03,
                    s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_dist_09, s_dist_10);
            __apiaryID__ = s_w_id + "|" + s_i_id;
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

    public static Stock.Epoxied makeOne(int s_i_id, int s_w_id) {
        int s_quantity = Routines.randomNumber(10, 100);
        float s_ytd = 0;
        int s_order_cnt = 0;
        int s_remote_cnt = 0;
        String s_data = Routines.makeDataField();

        return new Stock.Epoxied(s_i_id, s_w_id, s_order_cnt, s_remote_cnt, s_quantity, s_ytd, s_data,
                Routines.randomStr(24), Routines.randomStr(24), Routines.randomStr(24), Routines.randomStr(24),
                Routines.randomStr(24), Routines.randomStr(24), Routines.randomStr(24), Routines.randomStr(24),
                Routines.randomStr(24), Routines.randomStr(24));
    }

    public int s_i_id() {
        return s_i_id;
    }

    public int s_w_id() {
        return s_w_id;
    }

    public int s_order_cnt() {
        return s_order_cnt;
    }

    public int s_remote_cnt() {
        return s_remote_cnt;
    }

    public int s_quantity() {
        return s_quantity;
    }

    public float s_ytd() {
        return s_ytd;
    }

    public String s_data() {
        return s_data;
    }

    public String s_dist_01() {
        return s_dist_01;
    }

    public String s_dist_02() {
        return s_dist_02;
    }

    public String s_dist_03() {
        return s_dist_03;
    }

    public String s_dist_04() {
        return s_dist_04;
    }

    public String s_dist_05() {
        return s_dist_05;
    }

    public String s_dist_06() {
        return s_dist_06;
    }

    public String s_dist_07() {
        return s_dist_07;
    }

    public String s_dist_08() {
        return s_dist_08;
    }

    public String s_dist_09() {
        return s_dist_09;
    }

    public String s_dist_10() {
        return s_dist_10;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (Stock) obj;
        return this.s_i_id == that.s_i_id && this.s_w_id == that.s_w_id && this.s_order_cnt == that.s_order_cnt &&
                this.s_remote_cnt == that.s_remote_cnt && this.s_quantity == that.s_quantity &&
                Float.floatToIntBits(this.s_ytd) == Float.floatToIntBits(that.s_ytd) &&
                Objects.equals(this.s_data, that.s_data) && Objects.equals(this.s_dist_01, that.s_dist_01) &&
                Objects.equals(this.s_dist_02, that.s_dist_02) && Objects.equals(this.s_dist_03, that.s_dist_03) &&
                Objects.equals(this.s_dist_04, that.s_dist_04) && Objects.equals(this.s_dist_05, that.s_dist_05) &&
                Objects.equals(this.s_dist_06, that.s_dist_06) && Objects.equals(this.s_dist_07, that.s_dist_07) &&
                Objects.equals(this.s_dist_08, that.s_dist_08) && Objects.equals(this.s_dist_09, that.s_dist_09) &&
                Objects.equals(this.s_dist_10, that.s_dist_10);
    }

    @Override
    public int hashCode() {
        return Objects.hash(s_i_id, s_w_id, s_order_cnt, s_remote_cnt, s_quantity, s_ytd, s_data, s_dist_01, s_dist_02,
                s_dist_03, s_dist_04, s_dist_05, s_dist_06, s_dist_07, s_dist_08, s_dist_09, s_dist_10);
    }

    @Override
    public String toString() {
        return "Stock[" + "s_i_id=" + s_i_id + ", " + "s_w_id=" + s_w_id + ", " + "s_order_cnt=" + s_order_cnt + ", " +
                "s_remote_cnt=" + s_remote_cnt + ", " + "s_quantity=" + s_quantity + ", " + "s_ytd=" + s_ytd + ", " +
                "s_data=" + s_data + ", " + "s_dist_01=" + s_dist_01 + ", " + "s_dist_02=" + s_dist_02 + ", " +
                "s_dist_03=" + s_dist_03 + ", " + "s_dist_04=" + s_dist_04 + ", " + "s_dist_05=" + s_dist_05 + ", " +
                "s_dist_06=" + s_dist_06 + ", " + "s_dist_07=" + s_dist_07 + ", " + "s_dist_08=" + s_dist_08 + ", " +
                "s_dist_09=" + s_dist_09 + ", " + "s_dist_10=" + s_dist_10 + ']';
    }

}
