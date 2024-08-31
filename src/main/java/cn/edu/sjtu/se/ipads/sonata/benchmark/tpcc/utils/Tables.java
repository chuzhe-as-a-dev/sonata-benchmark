package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils;

public interface Tables {
    String item();
    String warehouse();
    String stock();
    String district();
    String customer();
    String history();
    String order();
    String newOrder();
    String orderLine();
}
