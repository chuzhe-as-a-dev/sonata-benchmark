package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders;

public interface Ddls {
    String warehouse();
    String item();
    String stock();
    String district();
    String customer();
    String history();
    String order();
    String newOrder();
    String orderLine();
    String customerIdx();
}
