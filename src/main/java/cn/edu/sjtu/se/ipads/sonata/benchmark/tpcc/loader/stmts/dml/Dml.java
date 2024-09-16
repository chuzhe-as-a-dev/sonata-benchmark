package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml;

public interface Dml {
    String clearTable(String tablePrefix, int wId);

    String countTable(String tablePrefix, int wId, String pk);

    String insertWarehouseOneItems();

    String insertOtherWarehouseItems(int wId);

    String insertWarehouses(int wId);

    String insertStocks(int wId);

    String insertDistricts(int wId);

    String resetDistrictOrderId(int wId);

    String insertCustomers(int wId);

    String insertHistories(int wId);

    String deleteBenchmarkTimeOrders(int wId);

    String insertOrders(int wId);

    String deleteAllNewOrders(int wId);

    String insertNewOrders(int wId);

    String deleteBenchmarkTimeOrderLines(int wId);

    String getOrderLineItemCounts(int wId);

    String insertOrderLines(int wId);

    String checkOrderLineItemCounts(int wId);

    String deleteExcessiveHistories(int wId);
}
