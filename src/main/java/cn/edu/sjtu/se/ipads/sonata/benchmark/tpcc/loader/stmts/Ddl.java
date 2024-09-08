package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts;

public interface Ddl {
    String warehouse(int wId);
    String item(int wId);
    String stock(int wId);
    String district(int wId);
    String customer(int wId);
    String history(int wId);
    String order(int wId);
    String newOrder(int wId);
    String orderLine(int wId);
    String customerIdx(int wId);
}
