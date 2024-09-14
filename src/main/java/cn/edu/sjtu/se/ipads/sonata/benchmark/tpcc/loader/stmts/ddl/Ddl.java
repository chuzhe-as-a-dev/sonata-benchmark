package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.ddl;

import java.util.List;

public interface Ddl {
    List<String> warehouse(int wId);
    List<String> item(int wId);
    List<String> stock(int wId);
    List<String> district(int wId);
    List<String> customer(int wId);
    List<String> history(int wId);
    List<String> order(int wId);
    List<String> newOrder(int wId);
    List<String> orderLine(int wId);
}
