package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Customer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.District;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Warehouse;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;

import javax.sql.DataSource;
import java.sql.Timestamp;

public class EpoxyPayment extends EpoxyTransaction {

    public static class Context {
        public final int warehouseId;
        public final int numWarehouses;
        public final int districtId;
        public final float paymentAmount;

        // populate in prologue
        public String warehouseName;
        public String districtName;
        public int customerDistrictId;
        public int customerWarehouseId;

        // populate in handleCustomer
        public int customerId;

        public Context(int warehouseId, int numWarehouses, int districtId, float paymentAmount) {
            this.warehouseId = warehouseId;
            this.numWarehouses = numWarehouses;
            this.districtId = districtId;
            this.paymentAmount = paymentAmount;
        }

        public boolean isLocalCustomer() {
            return customerWarehouseId == warehouseId;
        }
    }

    // language=GenericSQL
    public String getWarehouse = """
            select *
              from %s_epoxy_%%d
             where w_id = ?""".formatted(tables.warehouse());

    // language=GenericSQL
    public String getDistrict = """
            select *
              from %s_epoxy_%%d
             where d_w_id = ?
               and d_id = ?""".formatted(tables.district());

    private final EpoxyCustomerFinder customerFinder;

    public EpoxyPayment(Tables tables, DataSource dataSource, DbType dbType) {
        super(tables, dataSource, dbType);
        customerFinder = new EpoxyCustomerFinder(tables, dataSource);
    }

    public Context makeContext(int warehouseId, int numWarehouses) {
        int districtId = Routines.randomNumber(1, Constants.DIST_PER_WH);
        float paymentAmount = (float) (Routines.randomNumber(100, 500000) / 100.0);

        return new Context(warehouseId, numWarehouses, districtId, paymentAmount);
    }

    public Context prologue(SecondaryTxnContext secondaryTxnContext, Context context) throws Exception {
        int warehouseId = context.warehouseId;
        int numWarehouses = context.numWarehouses;
        int districtId = context.districtId;
        float paymentAmount = context.paymentAmount;

        Warehouse warehouse = getWarehouse(secondaryTxnContext, warehouseId);
        context.warehouseName = warehouse.w_name();
        updateWarehouse(secondaryTxnContext, warehouse, paymentAmount);

        District district = getDistrict(secondaryTxnContext, warehouseId, districtId);
        context.districtName = district.d_name();
        updateDistrict(secondaryTxnContext, district, paymentAmount);

        int x = numWarehouses > 1 ? Routines.randomNumber(1, 100) : 0;  // same x!
        context.customerDistrictId = getCustomerDistrictId(districtId, x);
        context.customerWarehouseId = getCustomerWarehouseId(warehouseId, numWarehouses, x);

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

    public void epilogue(SecondaryTxnContext secondaryTxnContext, Context context) {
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
        var stmt = getWarehouse.formatted(w_id) + secondaryTxnContext.getFilterClause() + "for update";
        return SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(w_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(Warehouse.class)
                .single());
    }

    private void updateWarehouse(SecondaryTxnContext secondaryTxnContext, Warehouse warehouse, float paymentAmount) {
        secondaryTxnContext.upsert(dbType, tables.warehouse() + "_epoxy_" + warehouse.w_id(),
                String.valueOf(warehouse.w_id()), warehouse.w_id(), warehouse.w_ytd() + paymentAmount,
                warehouse.w_tax(), warehouse.w_name(), warehouse.w_street_1(), warehouse.w_street_2(),
                warehouse.w_city(), warehouse.w_state(), warehouse.w_zip());
    }

    private District getDistrict(SecondaryTxnContext secondaryTxnContext, int w_id, int districtId) throws Exception {
        var stmt = getDistrict.formatted(w_id) + secondaryTxnContext.getFilterClause() + "for update";
        return SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(w_id)
                .param(districtId)
                .params(secondaryTxnContext.getFilterParams())
                .query(District.class)
                .single());
    }

    private void updateDistrict(SecondaryTxnContext secondaryTxnContext, District district, float paymentAmount) {
        secondaryTxnContext.upsert(dbType, tables.district() + "_epoxy_" + district.d_w_id(),
                district.d_w_id() + "|" + district.d_id(), district.d_w_id(), district.d_id(),
                district.d_ytd() + paymentAmount, district.d_tax(), district.d_next_o_id(), district.d_name(),
                district.d_street_1(), district.d_street_2(), district.d_city(), district.d_state(), district.d_zip());
    }

    private void updateBalanceCData(SecondaryTxnContext secondaryTxnContext, int warehouseId, int districtId,
            Customer customer, float paymentAmount) {
        String c_data = customer.c_id() + " " + customer.c_d_id() + " " + customer.c_w_id() + " " + districtId + " " +
                        warehouseId + " " + paymentAmount + " | " + customer.c_data();
        if (c_data.length() > 500) {
            c_data = c_data.substring(0, 500);
        }

        secondaryTxnContext.upsert(dbType, tables.customer() + "_epoxy_" + customer.c_w_id(),
                customer.c_w_id() + "|" + customer.c_d_id() + "|" + customer.c_id(), customer.c_w_id(),
                customer.c_d_id(), customer.c_id(), customer.c_discount(), customer.c_credit(), customer.c_last(),
                customer.c_first(), customer.c_credit_lim(), customer.c_balance() - paymentAmount,
                customer.c_ytd_payment() + paymentAmount, customer.c_payment_cnt() + 1, customer.c_delivery_cnt(),
                customer.c_street_1(), customer.c_street_2(), customer.c_city(), customer.c_state(), customer.c_zip(),
                customer.c_phone(), customer.c_since(), customer.c_middle(), c_data);
    }

    private void updateBalance(SecondaryTxnContext secondaryTxnContext, Customer customer, float paymentAmount) {
        secondaryTxnContext.upsert(dbType, tables.customer() + "_epoxy_" + customer.c_w_id(),
                customer.c_w_id() + "|" + customer.c_d_id() + "|" + customer.c_id(), customer.c_w_id(),
                customer.c_d_id(), customer.c_id(), customer.c_discount(), customer.c_credit(), customer.c_last(),
                customer.c_first(), customer.c_credit_lim(), customer.c_balance() - paymentAmount,
                customer.c_ytd_payment() + paymentAmount, customer.c_payment_cnt() + 1, customer.c_delivery_cnt(),
                customer.c_street_1(), customer.c_street_2(), customer.c_city(), customer.c_state(), customer.c_zip(),
                customer.c_phone(), customer.c_since(), customer.c_middle(), customer.c_data());
    }

    private void insertHistory(SecondaryTxnContext secondaryTxnContext, int w_id, int districtId,
            int customerDistrictId, int customerWarehouseId, float paymentAmount, String w_name, String d_name,
            int customerId) {
        var h_date = new Timestamp(System.currentTimeMillis());
        String h_data;
        if (w_name.length() > 10) {
            w_name = w_name.substring(0, 10);
        }
        if (d_name.length() > 10) {
            d_name = d_name.substring(0, 10);
        }
        h_data = w_name + "    " + d_name;

        secondaryTxnContext.upsert(dbType, tables.history() + "_epoxy_" + w_id,
                customerId + "|" + customerDistrictId + "|" + customerWarehouseId + "|" + h_date, customerId,
                customerDistrictId, customerWarehouseId, districtId, w_id, h_date, paymentAmount, h_data);
    }
}
