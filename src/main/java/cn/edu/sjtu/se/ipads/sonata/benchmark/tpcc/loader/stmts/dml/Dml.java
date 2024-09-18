package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.dml;

public interface Dml {
    default String dropTable(String table) {
        return "drop table if exists " + table;
    }

    default String countTable(String table, String pk) {
        return "select count(*) from (select count(*) from %s group by %s) as deduped".formatted(table, pk);
    }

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
