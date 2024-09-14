package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

import java.util.Objects;

public class Item {
    private final int i_id;
    private final String i_name;
    private final double i_price;
    private final String i_data;
    private final int i_im_id;

    public Item(int i_id, String i_name, double i_price, String i_data, int i_im_id) {
        this.i_id = i_id;
        this.i_name = i_name;
        this.i_price = i_price;
        this.i_data = i_data;
        this.i_im_id = i_im_id;
    }

    public static class Epoxied extends Item {
        private final String __apiaryID__;
        private final long __beginVersion__ = 0;
        private final long __endVersion__ = Long.MAX_VALUE;

        public Epoxied(int i_id, String i_name, double i_price, String i_data, int i_im_id) {
            super(i_id, i_name, i_price, i_data, i_im_id);
            __apiaryID__ = String.valueOf(i_id);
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

    static public Item.Epoxied makeOne(int i_id) {
        String i_name = Routines.randomStr(Routines.randomNumber(14, 24));
        double i_price = Routines.randomNumber(100, 10000) / 100.0;
        String i_data = Routines.makeDataField();
        int i_im_id = Routines.randomNumber(1, 10000);

        return new Item.Epoxied(i_id, i_name, i_price, i_data, i_im_id);
    }

    public int i_id() {
        return i_id;
    }

    public String i_name() {
        return i_name;
    }

    public double i_price() {
        return i_price;
    }

    public String i_data() {
        return i_data;
    }

    public int i_im_id() {
        return i_im_id;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (Item) obj;
        return this.i_id == that.i_id && Objects.equals(this.i_name, that.i_name) &&
                Double.doubleToLongBits(this.i_price) == Double.doubleToLongBits(that.i_price) &&
                Objects.equals(this.i_data, that.i_data) && this.i_im_id == that.i_im_id;
    }

    @Override
    public int hashCode() {
        return Objects.hash(i_id, i_name, i_price, i_data, i_im_id);
    }

    @Override
    public String toString() {
        return "Item[" + "i_id=" + i_id + ", " + "i_name=" + i_name + ", " + "i_price=" + i_price + ", " + "i_data=" +
                i_data + ", " + "i_im_id=" + i_im_id + ']';
    }

}
