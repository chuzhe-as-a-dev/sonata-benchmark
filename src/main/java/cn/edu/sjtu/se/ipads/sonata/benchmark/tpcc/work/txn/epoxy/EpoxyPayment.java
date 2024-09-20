package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Customer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.District;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Warehouse;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.exception.EpoxySnapshotIsolationAnomalyException;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;

import javax.sql.DataSource;
import java.sql.Timestamp;

public class EpoxyPayment extends EpoxyTransaction {

    private final EpoxyCustomerFinder customerFinder;
    // language=GenericSQL
    public String getWarehouse = """
            select *
              from %s
             where w_id = ?""";

    // language=GenericSQL
    public String getDistrict = """
            select *
              from %s
             where d_w_id = ?
               and d_id = ?""";

    public EpoxyPayment(Tables tables, DataSource dataSource, DbType dbType) {
        super(tables, dataSource, dbType);
        customerFinder = new EpoxyCustomerFinder(tables, dataSource);
    }

    public Context makeContext(int warehouseId, int numWarehouses, int numPartitions) {
        int partitionId = Routines.getPartitionId(warehouseId, numPartitions);
        int districtId = Routines.randomNumber(1, Constants.DIST_PER_WH);
        float paymentAmount = (float) (Routines.randomNumber(100, 500000) / 100.0);

        int x = numWarehouses > 1 ? Routines.randomNumber(1, 100) : 0;  // same x!
        int customerDistrictId = getCustomerDistrictId(districtId, x);
        int customerWarehouseId = getCustomerWarehouseId(warehouseId, numWarehouses, x);
        int customerPartitionId = Routines.getPartitionId(customerWarehouseId, numPartitions);

        return new Context(partitionId, warehouseId, districtId, paymentAmount, customerDistrictId, customerWarehouseId,
                customerPartitionId);
    }

    public Context prologue(SecondaryTxnContext secondaryTxnContext, Context context) throws Exception {
        int warehouseId = context.warehouseId;
        int districtId = context.districtId;
        float paymentAmount = context.paymentAmount;

        Warehouse warehouse = getWarehouse(secondaryTxnContext, warehouseId);
        context.warehouseName = warehouse.w_name();
        updateWarehouse(secondaryTxnContext, warehouse, paymentAmount);

        District district = getDistrict(secondaryTxnContext, warehouseId, districtId);
        context.districtName = district.d_name();
        updateDistrict(secondaryTxnContext, district, paymentAmount);

        return context;
    }

    public Context handleCustomer(SecondaryTxnContext secondaryTxnContext, Context context) throws Exception {
        int warehouseId = context.warehouseId;
        int districtId = context.districtId;
        float paymentAmount = context.paymentAmount;
        int customerDistrictId = context.customerDistrictId;
        int customerWarehouseId = context.customerWarehouseId;

        context.customerId = handleCustomer(secondaryTxnContext, customerWarehouseId, customerDistrictId, paymentAmount,
                warehouseId, districtId);

        return context;
    }

    public void epilogue(SecondaryTxnContext secondaryTxnContext, Context context) throws Exception {
        int warehouseId = context.warehouseId;
        int districtId = context.districtId;
        float paymentAmount = context.paymentAmount;
        String warehouseName = context.warehouseName;
        String districtName = context.districtName;
        int customerDistrictId = context.customerDistrictId;
        int customerWarehouseId = context.customerWarehouseId;
        int customerId = context.customerId;

        insertHistory(secondaryTxnContext, warehouseId, districtId, customerDistrictId, customerWarehouseId,
                paymentAmount, warehouseName, districtName, customerId);
    }

    private int handleCustomer(SecondaryTxnContext secondaryTxnContext, int customerWarehouseId, int customerDistrictId,
            float paymentAmount, int paymentWarehouseId, int paymentDistrictId) throws Exception {
        Customer customer = customerFinder.getCustomer(secondaryTxnContext, customerDistrictId, customerWarehouseId);

        if (customer.c_credit().equals("BC")) {
            // bad credit
            updateBalanceCData(secondaryTxnContext, paymentWarehouseId, paymentDistrictId, customer, paymentAmount);
        } else {
            // GoodCredit
            updateBalance(secondaryTxnContext, customer, paymentAmount);
        }

        return customer.c_id();
    }

    private int getCustomerDistrictId(int districtId, int x) {
        if (x <= 85) {
            return districtId;
        } else {
            return Routines.randomNumber(1, Constants.DIST_PER_WH);
        }
    }

    private int getCustomerWarehouseId(int w_id, int numWarehouses, int x) {
        int customerWarehouseId;
        if (x <= 85) {
            customerWarehouseId = w_id;
        } else {
            do {
                customerWarehouseId = Routines.randomNumber(1, numWarehouses);
            } while (customerWarehouseId == w_id && numWarehouses > 1);
        }
        return customerWarehouseId;
    }

    private Warehouse getWarehouse(SecondaryTxnContext secondaryTxnContext, int w_id) throws Exception {
        var stmt = getWarehouse.formatted(tables.warehouse(w_id)) + secondaryTxnContext.getFilterClause();
        return SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(w_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(Warehouse.class)
                .single());
    }

    private void updateWarehouse(SecondaryTxnContext secondaryTxnContext, Warehouse warehouse,
            float paymentAmount) throws Exception {
        int result = secondaryTxnContext.upsert(dbType, tables.warehouse(warehouse.w_id()),
                String.valueOf(warehouse.w_id()), warehouse.w_id(), warehouse.w_ytd() + paymentAmount,
                warehouse.w_tax(), warehouse.w_name(), warehouse.w_street_1(), warehouse.w_street_2(),
                warehouse.w_city(), warehouse.w_state(), warehouse.w_zip());
        if (result == 0) {
            throw new EpoxySnapshotIsolationAnomalyException(
                    "A concurrent transaction has updated the same warehouse row and has already committed");
        }
    }

    private District getDistrict(SecondaryTxnContext secondaryTxnContext, int w_id, int districtId) throws Exception {
        var stmt = getDistrict.formatted(tables.district(w_id)) + secondaryTxnContext.getFilterClause();
        return SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(w_id)
                .param(districtId)
                .params(secondaryTxnContext.getFilterParams())
                .query(District.class)
                .single());
    }

    private void updateDistrict(SecondaryTxnContext secondaryTxnContext, District district,
            float paymentAmount) throws Exception {
        int result = secondaryTxnContext.upsert(dbType, tables.district(district.d_w_id()),
                district.d_w_id() + "|" + district.d_id(), district.d_w_id(), district.d_id(),
                district.d_ytd() + paymentAmount, district.d_tax(), district.d_next_o_id(), district.d_name(),
                district.d_street_1(), district.d_street_2(), district.d_city(), district.d_state(), district.d_zip());
        if (result == 0) {
            throw new EpoxySnapshotIsolationAnomalyException(
                    "A concurrent transaction has updated the same district row and has already committed");
        }
    }

    private void updateBalanceCData(SecondaryTxnContext secondaryTxnContext, int warehouseId, int districtId,
            Customer c, float paymentAmount) throws Exception {
        String c_data = c.c_id() + " " + c.c_d_id() + " " + c.c_w_id() + " " + districtId + " " + warehouseId + " " +
                        paymentAmount + " | " + c.c_data();
        if (c_data.length() > 500) {
            c_data = c_data.substring(0, 500);
        }

        int result = secondaryTxnContext.upsert(dbType, tables.customer(c.c_w_id()),
                c.c_w_id() + "|" + c.c_d_id() + "|" + c.c_id(), c.c_w_id(), c.c_d_id(), c.c_id(), c.c_discount(),
                c.c_credit(), c.c_last(), c.c_first(), c.c_credit_lim(), c.c_balance() - paymentAmount,
                c.c_ytd_payment() + paymentAmount, c.c_payment_cnt() + 1, c.c_delivery_cnt(), c.c_street_1(),
                c.c_street_2(), c.c_city(), c.c_state(), c.c_zip(), c.c_phone(), c.c_since(), c.c_middle(), c_data);
        if (result == 0) {
            throw new EpoxySnapshotIsolationAnomalyException(
                    "A concurrent transaction has updated the same customer row and has already committed");
        }
    }

    private void updateBalance(SecondaryTxnContext secondaryTxnContext, Customer c,
            float paymentAmount) throws Exception {
        int result = secondaryTxnContext.upsert(dbType, tables.customer(c.c_w_id()),
                c.c_w_id() + "|" + c.c_d_id() + "|" + c.c_id(), c.c_w_id(), c.c_d_id(), c.c_id(), c.c_discount(),
                c.c_credit(), c.c_last(), c.c_first(), c.c_credit_lim(), c.c_balance() - paymentAmount,
                c.c_ytd_payment() + paymentAmount, c.c_payment_cnt() + 1, c.c_delivery_cnt(), c.c_street_1(),
                c.c_street_2(), c.c_city(), c.c_state(), c.c_zip(), c.c_phone(), c.c_since(), c.c_middle(), c.c_data());
        if (result == 0) {
            throw new EpoxySnapshotIsolationAnomalyException(
                    "A concurrent transaction has updated the same customer row and has already committed");
        }
    }

    private void insertHistory(SecondaryTxnContext secondaryTxnContext, int w_id, int districtId,
            int customerDistrictId, int customerWarehouseId, float paymentAmount, String w_name, String d_name,
            int customerId) throws Exception {
        var h_date = new Timestamp(System.currentTimeMillis());
        String h_data;
        if (w_name.length() > 10) {
            w_name = w_name.substring(0, 10);
        }
        if (d_name.length() > 10) {
            d_name = d_name.substring(0, 10);
        }
        h_data = w_name + "    " + d_name;

        secondaryTxnContext.upsert(dbType, tables.history(w_id),
                customerId + "|" + customerDistrictId + "|" + customerWarehouseId + "|" + h_date, customerId,
                customerDistrictId, customerWarehouseId, districtId, w_id, h_date, paymentAmount, h_data);
    }

    public static class Context {
        public final int partitionId;
        public final int warehouseId;
        public final int districtId;
        public final float paymentAmount;
        public final int customerDistrictId;
        public final int customerWarehouseId;
        public final int customerPartitionId;

        // populate in prologue
        public String warehouseName;
        public String districtName;

        // populate in handleCustomer
        public int customerId;

        public Context(int partitionId, int warehouseId, int districtId, float paymentAmount, int customerDistrictId,
                int customerWarehouseId, int customerPartitionId) {
            this.partitionId = partitionId;
            this.warehouseId = warehouseId;
            this.districtId = districtId;
            this.paymentAmount = paymentAmount;
            this.customerDistrictId = customerDistrictId;
            this.customerWarehouseId = customerWarehouseId;
            this.customerPartitionId = customerPartitionId;
        }

        public boolean isPartitionLocalCustomer() {
            return customerPartitionId == partitionId;
        }
    }
}
