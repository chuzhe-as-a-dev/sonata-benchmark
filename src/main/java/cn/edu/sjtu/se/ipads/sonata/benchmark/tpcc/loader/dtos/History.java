package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

import java.sql.Timestamp;
import java.util.Objects;

public class History {
    private final int h_c_id;
    private final int h_c_d_id;
    private final int h_c_w_id;
    private final int h_d_id;
    private final int h_w_id;
    private final Timestamp h_date;
    private final float h_amount;
    private final String h_data;

    public History(int h_c_id, int h_c_d_id, int h_c_w_id, int h_d_id, int h_w_id, Timestamp h_date, float h_amount,
            String h_data) {
        this.h_c_id = h_c_id;
        this.h_c_d_id = h_c_d_id;
        this.h_c_w_id = h_c_w_id;
        this.h_d_id = h_d_id;
        this.h_w_id = h_w_id;
        this.h_date = h_date;
        this.h_amount = h_amount;
        this.h_data = h_data;
    }

    public static class Epoxied extends History {
        private final String __apiaryID__;
        private final long __beginVersion__ = 0;
        private final long __endVersion__ = Long.MAX_VALUE;

        public Epoxied(int h_c_id, int h_c_d_id, int h_c_w_id, int h_d_id, int h_w_id, Timestamp h_date, float h_amount,
                String h_data) {
            super(h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data);

            // By spec this is not unique, but it indeed practically is, so we use it as id for Epoxy.
            __apiaryID__ = h_c_id + "|" + h_c_d_id + "|" + h_c_w_id + "|" + h_date;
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

    public static History.Epoxied makeOne(int c_id, int c_d_id, int c_w_id) {
        return new History.Epoxied(c_id, c_d_id, c_w_id, c_d_id, c_w_id, new Timestamp(System.currentTimeMillis()), 10,
                Routines.randomStr(Routines.randomNumber(10, 24)));
    }

    public int h_c_id() {
        return h_c_id;
    }

    public int h_c_d_id() {
        return h_c_d_id;
    }

    public int h_c_w_id() {
        return h_c_w_id;
    }

    public int h_d_id() {
        return h_d_id;
    }

    public int h_w_id() {
        return h_w_id;
    }

    public Timestamp h_date() {
        return h_date;
    }

    public float h_amount() {
        return h_amount;
    }

    public String h_data() {
        return h_data;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (History) obj;
        return this.h_c_id == that.h_c_id && this.h_c_d_id == that.h_c_d_id && this.h_c_w_id == that.h_c_w_id &&
                this.h_d_id == that.h_d_id && this.h_w_id == that.h_w_id && Objects.equals(this.h_date, that.h_date) &&
                Float.floatToIntBits(this.h_amount) == Float.floatToIntBits(that.h_amount) &&
                Objects.equals(this.h_data, that.h_data);
    }

    @Override
    public int hashCode() {
        return Objects.hash(h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data);
    }

    @Override
    public String toString() {
        return "History[" + "h_c_id=" + h_c_id + ", " + "h_c_d_id=" + h_c_d_id + ", " + "h_c_w_id=" + h_c_w_id + ", " +
                "h_d_id=" + h_d_id + ", " + "h_w_id=" + h_w_id + ", " + "h_date=" + h_date + ", " + "h_amount=" +
                h_amount + ", " + "h_data=" + h_data + ']';
    }

}
