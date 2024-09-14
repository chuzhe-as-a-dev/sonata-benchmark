package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import java.util.Objects;

public class NewOrder {
    private final int no_o_id;
    private final int no_d_id;
    private final int no_w_id;

    public NewOrder(int no_o_id, int no_d_id, int no_w_id) {
        this.no_o_id = no_o_id;
        this.no_d_id = no_d_id;
        this.no_w_id = no_w_id;
    }

    public static class Epoxied extends NewOrder {
        private final String __apiaryID__;
        private final long __beginVersion__ = 0;
        private final long __endVersion__ = Long.MAX_VALUE;

        public Epoxied(int no_o_id, int no_d_id, int no_w_id) {
            super(no_o_id, no_d_id, no_w_id);
            __apiaryID__ = no_w_id + "|" + no_d_id + "|" + no_o_id;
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

    public static NewOrder.Epoxied makeOne(int no_o_id, int no_d_id, int no_w_id) {
        return new NewOrder.Epoxied(no_o_id, no_d_id, no_w_id);
    }

    public int no_o_id() {
        return no_o_id;
    }

    public int no_d_id() {
        return no_d_id;
    }

    public int no_w_id() {
        return no_w_id;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (NewOrder) obj;
        return this.no_o_id == that.no_o_id && this.no_d_id == that.no_d_id && this.no_w_id == that.no_w_id;
    }

    @Override
    public int hashCode() {
        return Objects.hash(no_o_id, no_d_id, no_w_id);
    }

    @Override
    public String toString() {
        return "NewOrder[" + "no_o_id=" + no_o_id + ", " + "no_d_id=" + no_d_id + ", " + "no_w_id=" + no_w_id + ']';
    }

}
