package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

import java.sql.Timestamp;
import java.util.Objects;

public class Order {
    private final int o_id;
    private final int o_d_id;
    private final int o_w_id;
    private final int o_c_id;
    private final Integer o_carrier_id;
    private final int o_ol_cnt;
    private final int o_all_local;
    private final Timestamp o_entry_d;

    public Order(int o_id, int o_d_id, int o_w_id, int o_c_id, Integer o_carrier_id, int o_ol_cnt, int o_all_local,
            Timestamp o_entry_d) {
        this.o_id = o_id;
        this.o_d_id = o_d_id;
        this.o_w_id = o_w_id;
        this.o_c_id = o_c_id;
        this.o_carrier_id = o_carrier_id;
        this.o_ol_cnt = o_ol_cnt;
        this.o_all_local = o_all_local;
        this.o_entry_d = o_entry_d;
    }

    public static class Epoxied extends Order {
        private final String __apiaryID__;
        private final long __beginVersion__ = 0;
        private final long __endVersion__ = Long.MAX_VALUE;

        public Epoxied(int o_id, int o_d_id, int o_w_id, int o_c_id, Integer o_carrier_id, int o_ol_cnt,
                int o_all_local, Timestamp o_entry_d) {
            super(o_id, o_d_id, o_w_id, o_c_id, o_carrier_id, o_ol_cnt, o_all_local, o_entry_d);
            __apiaryID__ = o_w_id + "|" + o_d_id + "|" + o_id;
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

    public static Order.Epoxied makeOne(int o_id, int o_d_id, int o_w_id, int o_c_id) {
        // o_carrier_id is set *only* for orders with ids < 2101 [4.3.3.1]
        Integer o_carrier_id;
        if (o_id < Constants.FIRST_UNPROCESSED_O_ID) {
            o_carrier_id = Routines.randomNumber(1, 10);
        } else {
            o_carrier_id = null;
        }
        int o_ol_cnt = Routines.randomNumber(5, 15);
        int o_all_local = 1;

        return new Order.Epoxied(o_id, o_d_id, o_w_id, o_c_id, o_carrier_id, o_ol_cnt, o_all_local,
                new Timestamp(System.currentTimeMillis()));
    }

    public int o_id() {
        return o_id;
    }

    public int o_d_id() {
        return o_d_id;
    }

    public int o_w_id() {
        return o_w_id;
    }

    public int o_c_id() {
        return o_c_id;
    }

    public Integer o_carrier_id() {
        return o_carrier_id;
    }

    public int o_ol_cnt() {
        return o_ol_cnt;
    }

    public int o_all_local() {
        return o_all_local;
    }

    public Timestamp o_entry_d() {
        return o_entry_d;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (Order) obj;
        return this.o_id == that.o_id && this.o_d_id == that.o_d_id && this.o_w_id == that.o_w_id &&
                this.o_c_id == that.o_c_id && Objects.equals(this.o_carrier_id, that.o_carrier_id) &&
                this.o_ol_cnt == that.o_ol_cnt && this.o_all_local == that.o_all_local &&
                Objects.equals(this.o_entry_d, that.o_entry_d);
    }

    @Override
    public int hashCode() {
        return Objects.hash(o_id, o_d_id, o_w_id, o_c_id, o_carrier_id, o_ol_cnt, o_all_local, o_entry_d);
    }

    @Override
    public String toString() {
        return "Order[" + "o_id=" + o_id + ", " + "o_d_id=" + o_d_id + ", " + "o_w_id=" + o_w_id + ", " + "o_c_id=" +
                o_c_id + ", " + "o_carrier_id=" + o_carrier_id + ", " + "o_ol_cnt=" + o_ol_cnt + ", " + "o_all_local=" +
                o_all_local + ", " + "o_entry_d=" + o_entry_d + ']';
    }

}
