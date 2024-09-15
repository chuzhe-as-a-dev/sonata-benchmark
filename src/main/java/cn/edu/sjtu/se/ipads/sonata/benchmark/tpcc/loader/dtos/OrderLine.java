package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import lombok.Getter;

import java.sql.Timestamp;
import java.util.Objects;

@Getter  // for jackson serialization
public class OrderLine {
    private final int ol_o_id;
    private final int ol_d_id;
    private final int ol_w_id;
    private final int ol_number;
    private final int ol_i_id;
    private final int ol_supply_w_id;
    private final int ol_quantity;
    private final Timestamp ol_delivery_d;
    private final float ol_amount;
    private final String ol_dist_info;

    public OrderLine(int ol_o_id, int ol_d_id, int ol_w_id, int ol_number, int ol_i_id, int ol_supply_w_id,
            int ol_quantity, Timestamp ol_delivery_d, float ol_amount, String ol_dist_info) {
        this.ol_o_id = ol_o_id;
        this.ol_d_id = ol_d_id;
        this.ol_w_id = ol_w_id;
        this.ol_number = ol_number;
        this.ol_i_id = ol_i_id;
        this.ol_supply_w_id = ol_supply_w_id;
        this.ol_quantity = ol_quantity;
        this.ol_delivery_d = ol_delivery_d;
        this.ol_amount = ol_amount;
        this.ol_dist_info = ol_dist_info;
    }

    public static class Epoxied extends OrderLine {
        private final String __apiaryID__;
        private final long __beginVersion__ = 0;
        private final long __endVersion__ = Long.MAX_VALUE;

        public Epoxied(int ol_o_id, int ol_d_id, int ol_w_id, int ol_number, int ol_i_id, int ol_supply_w_id,
                int ol_quantity, Timestamp ol_delivery_d, float ol_amount, String ol_dist_info) {
            super(ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_delivery_d, ol_amount,
                    ol_dist_info);
            __apiaryID__ = ol_w_id + "|" + ol_d_id + "|" + ol_o_id + "|" + ol_number;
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

    public static OrderLine.Epoxied makeOne(int ol_o_id, int ol_d_id, int ol_w_id, int ol_number) {
        var ol_i_id = Routines.randomNumber(1, Constants.ITEM_COUNT);
        Timestamp ol_delivery_d;
        float ol_amount;
        if (ol_o_id < Constants.FIRST_UNPROCESSED_O_ID) {
            ol_delivery_d = new Timestamp(System.currentTimeMillis());
            ol_amount = 0;
        } else {
            ol_delivery_d = null;
            // random within [0.01 ... 9,999.99]
            ol_amount = (float) (Routines.randomNumber(1, 999999) / 100.0);
        }
        var ol_quantity = 5;
        var ol_dist_info = Routines.randomStr(24);

        return new OrderLine.Epoxied(ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_w_id, // ol_supply_w_id
                ol_quantity, ol_delivery_d, ol_amount, ol_dist_info);
    }

    public int ol_o_id() {
        return ol_o_id;
    }

    public int ol_d_id() {
        return ol_d_id;
    }

    public int ol_w_id() {
        return ol_w_id;
    }

    public int ol_number() {
        return ol_number;
    }

    public int ol_i_id() {
        return ol_i_id;
    }

    public int ol_supply_w_id() {
        return ol_supply_w_id;
    }

    public int ol_quantity() {
        return ol_quantity;
    }

    public Timestamp ol_delivery_d() {
        return ol_delivery_d;
    }

    public float ol_amount() {
        return ol_amount;
    }

    public String ol_dist_info() {
        return ol_dist_info;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (OrderLine) obj;
        return this.ol_o_id == that.ol_o_id && this.ol_d_id == that.ol_d_id && this.ol_w_id == that.ol_w_id &&
                this.ol_number == that.ol_number && this.ol_i_id == that.ol_i_id &&
                this.ol_supply_w_id == that.ol_supply_w_id && this.ol_quantity == that.ol_quantity &&
                Objects.equals(this.ol_delivery_d, that.ol_delivery_d) &&
                Float.floatToIntBits(this.ol_amount) == Float.floatToIntBits(that.ol_amount) &&
                Objects.equals(this.ol_dist_info, that.ol_dist_info);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ol_o_id, ol_d_id, ol_w_id, ol_number, ol_i_id, ol_supply_w_id, ol_quantity, ol_delivery_d,
                ol_amount, ol_dist_info);
    }

    @Override
    public String toString() {
        return "OrderLine[" + "ol_o_id=" + ol_o_id + ", " + "ol_d_id=" + ol_d_id + ", " + "ol_w_id=" + ol_w_id + ", " +
                "ol_number=" + ol_number + ", " + "ol_i_id=" + ol_i_id + ", " + "ol_supply_w_id=" + ol_supply_w_id +
                ", " + "ol_quantity=" + ol_quantity + ", " + "ol_delivery_d=" + ol_delivery_d + ", " + "ol_amount=" +
                ol_amount + ", " + "ol_dist_info=" + ol_dist_info + ']';
    }

}
