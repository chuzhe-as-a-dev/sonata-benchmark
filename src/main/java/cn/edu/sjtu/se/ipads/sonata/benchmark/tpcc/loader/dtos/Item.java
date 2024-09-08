package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;

public record Item(int i_id, String i_name, double i_price, String i_data, int i_im_id) {
    static public Item makeOne(int i_id) {
        String i_name = Routines.randomStr(Routines.randomNumber(14, 24));
        double i_price = Routines.randomNumber(100, 10000) / 100.0;
        String i_data = Routines.makeDataField();
        int i_im_id = Routines.randomNumber(1, 10000);

        return new Item(i_id, i_name, i_price, i_data, i_im_id);
    }
}
