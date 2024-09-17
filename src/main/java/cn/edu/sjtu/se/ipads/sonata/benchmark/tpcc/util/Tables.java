package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util;

public interface Tables {
    String item(int wId);
    String warehouse(int wId);
    String stock(int wId);
    String district(int wId);
    String customer(int wId);
    String history(int wId);
    String order(int wId);
    String newOrder(int wId);
    String orderLine(int wId);
}
