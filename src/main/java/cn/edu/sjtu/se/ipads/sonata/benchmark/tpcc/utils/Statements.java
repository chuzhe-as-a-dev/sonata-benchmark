package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils;

public interface Statements {
    String warehouseDdl();
    String itemDdl();
    String stockDdl();
    String districtDdl();
    String customerDdl();
    String historyDdl();
    String orderDdl();
    String newOrderDdl();
    String orderLineDdl();
    String customerIdxDdl();
}
