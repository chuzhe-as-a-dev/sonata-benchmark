package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;

public class Payment extends Transaction {

    private final CustomerFinder customerFinder;
    // language=GenericSQL
    public String updateWarehouse = """
            update %s
               set w_ytd = w_ytd + :amount
             where w_id = :w_id""";
    // language=GenericSQL
    public String getWarehouse = """
            select w_street_1, w_street_2, w_city, w_state, w_zip, w_name
              from %s
             where w_id = :w_id""";
    // language=GenericSQL
    public String updateDistrict = """
            update %s
               set d_ytd = d_ytd + :amount
             where d_w_id = :d_w_id
               and d_id = :d_id""";
    // language=GenericSQL
    public String getDistrict = """
            select d_street_1, d_street_2, d_city, d_state, d_zip, d_name
              from %s
             where d_w_id = :d_w_id
               and d_id = :d_id""";
    // language=GenericSQL
    public String getCustomerData = """
            select c_data
              from %s
             where c_w_id = :c_w_id
               and c_d_id = :c_d_id
               and c_id = :c_id""";
    // language=GenericSQL
    public String updateCustomerWithData = """
            update %s
               set c_balance = :c_balance,
                   c_ytd_payment = :c_ytd_payment,
                   c_payment_cnt = :c_payment_cnt,
                   c_data = :c_data
             where c_w_id = :c_w_id
               and c_d_id = :c_d_id
               and c_id = :c_id""";
    // language=GenericSQL
    public String updateCustomer = """
            update %s
               set c_balance = :c_balance,
                   c_ytd_payment = :c_ytd_payment,
                   c_payment_cnt = :c_payment_cnt
             where c_w_id = :c_w_id
               and c_d_id = :c_d_id
               and c_id = :c_id""";
    // language=GenericSQL
    public String insertHistory = """
            insert into %s (h_c_d_id, h_c_w_id, h_c_id, h_d_id, h_w_id, h_date, h_amount, h_data)
            values (:h_c_d_id, :h_c_w_id, :h_c_id, :h_d_id, :h_w_id, :h_date, :h_amount, :h_data)""";


    public Payment(Tables tables, DataSource dataSource) {
        super(tables, dataSource);
        customerFinder = new CustomerFinder(tables, dataSource);
    }

    public static Context makeContext(int warehouseId, int numWarehouses, int numPartitions) {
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

    private static int getCustomerDistrictId(int districtId, int x) {
        if (x <= 85) {
            return districtId;
        } else {
            return Routines.randomNumber(1, Constants.DIST_PER_WH);
        }
    }

    private static int getCustomerWarehouseId(int w_id, int numWarehouses, int x) {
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

    public Payment.Context prologue(Payment.Context context) {
        int warehouseId = context.warehouseId;
        int districtId = context.districtId;
        float paymentAmount = context.paymentAmount;

        updateWarehouse(warehouseId, paymentAmount);
        String warehouseName = getWarehouseReturningName(warehouseId);
        updateDistrict(warehouseId, districtId, paymentAmount);
        String districtName = getDistrict(warehouseId, districtId);

        context.warehouseName = warehouseName;
        context.districtName = districtName;

        return context;
    }

    public void epilogue(Payment.Context context) {
        int warehouseId = context.warehouseId;
        int districtId = context.districtId;
        float paymentAmount = context.paymentAmount;
        String warehouseName = context.warehouseName;
        String districtName = context.districtName;
        int customerDistrictId = context.customerDistrictId;
        int customerWarehouseId = context.customerWarehouseId;
        int customerId = context.customerId;

        insertHistory(warehouseId, districtId, customerDistrictId, customerWarehouseId, paymentAmount, warehouseName,
                districtName, customerId);
    }

    public CustomerFinder.Customer handleCustomer(int customerWarehouseId, int customerDistrictId, float paymentAmount,
            int paymentWarehouseId, int paymentDistrictId) {
        CustomerFinder.Customer customer = customerFinder.getCustomer(customerDistrictId, customerWarehouseId);

        customer.c_balance -= paymentAmount;
        customer.c_ytd_payment += paymentAmount;
        customer.c_payment_cnt += 1;

        if (customer.c_credit.equals("BC")) {
            // bad credit
            customer.c_data = getCData(paymentWarehouseId, paymentDistrictId, customerDistrictId, customerWarehouseId,
                    paymentAmount, customer);
            updateBalanceCData(customerDistrictId, customerWarehouseId, customer);
        } else {
            // GoodCredit
            updateBalance(customerDistrictId, customerWarehouseId, customer);
        }

        return customer;
    }

    private void updateWarehouse(int w_id, float paymentAmount) {
        int result = jdbcClient.sql(updateWarehouse.formatted(tables.warehouse(w_id)))
                .param("amount", BigDecimal.valueOf(paymentAmount))
                .param("w_id", w_id)
                .update();
        if (result == 0) {
            throw new RuntimeException("Warehouse w_id=" + w_id + " not found!");
        }
    }

    private String getWarehouseReturningName(int w_id) {
        var row = jdbcClient.sql(getWarehouse.formatted(tables.warehouse(w_id)))
                .param("w_id", w_id)
                .query()
                .singleRow();
        return (String) row.get("w_name");
    }

    private void updateDistrict(int w_id, int districtId, float paymentAmount) {
        int result = jdbcClient.sql(updateDistrict.formatted(tables.district(w_id)))
                .param("amount", BigDecimal.valueOf(paymentAmount))
                .param("d_w_id", w_id)
                .param("d_id", districtId)
                .update();
        if (result == 0) {
            throw new RuntimeException("District w_id=" + w_id + " d_id=" + districtId + " not found!");
        }
    }

    private String getDistrict(int w_id, int districtId) {
        var row = jdbcClient.sql(getDistrict.formatted(tables.district(w_id)))
                .param("d_w_id", w_id)
                .param("d_id", districtId)
                .query()
                .singleRow();
        return (String) row.get("d_name");
    }

    private String getCData(int w_id, int districtId, int customerDistrictId, int customerWarehouseId,
            float paymentAmount, CustomerFinder.Customer c) {
        String c_data = jdbcClient.sql(getCustomerData.formatted(tables.customer(customerWarehouseId)))
                .param("c_w_id", customerWarehouseId)
                .param("c_d_id", customerDistrictId)
                .param("c_id", c.c_id)
                .query(String.class)
                .single();

        c_data = c.c_id + " " + customerDistrictId + " " + customerWarehouseId + " " + districtId + " " + w_id + " " +
                 paymentAmount + " | " + c_data;
        if (c_data.length() > 500) {
            c_data = c_data.substring(0, 500);
        }

        return c_data;
    }

    private void updateBalanceCData(int customerDistrictId, int customerWarehouseId, CustomerFinder.Customer c) {
        int result = jdbcClient.sql(updateCustomerWithData.formatted(tables.customer(customerWarehouseId)))
                .param("c_balance", c.c_balance)
                .param("c_ytd_payment", c.c_ytd_payment)
                .param("c_payment_cnt", c.c_payment_cnt)
                .param("c_data", c.c_data)
                .param("c_w_id", customerWarehouseId)
                .param("c_d_id", customerDistrictId)
                .param("c_id", c.c_id)
                .update();
        if (result == 0) {
            throw new RuntimeException(
                    "Error in PYMNT Txn updating Customer c_id=" + c.c_id + " c_w_id=" + customerWarehouseId +
                    " c_d_id=" + customerDistrictId);
        }
    }

    private void updateBalance(int customerDistrictId, int customerWarehouseId, CustomerFinder.Customer c) {
        int result = jdbcClient.sql(updateCustomer.formatted(tables.customer(customerWarehouseId)))
                .param("c_balance", c.c_balance)
                .param("c_ytd_payment", c.c_ytd_payment)
                .param("c_payment_cnt", c.c_payment_cnt)
                .param("c_w_id", customerWarehouseId)
                .param("c_d_id", customerDistrictId)
                .param("c_id", c.c_id)
                .update();

        if (result == 0) {
            throw new RuntimeException(
                    "C_ID=" + c.c_id + " C_W_ID=" + customerWarehouseId + " C_D_ID=" + customerDistrictId +
                    " not found!");
        }
    }

    private void insertHistory(int w_id, int districtId, int customerDistrictId, int customerWarehouseId,
            float paymentAmount, String w_name, String d_name, int customerId) {
        if (w_name.length() > 10) {
            w_name = w_name.substring(0, 10);
        }
        if (d_name.length() > 10) {
            d_name = d_name.substring(0, 10);
        }
        String h_data = w_name + "    " + d_name;

        jdbcClient.sql(insertHistory.formatted(tables.history(w_id)))
                .param("h_c_d_id", customerDistrictId)
                .param("h_c_w_id", customerWarehouseId)
                .param("h_c_id", customerId)
                .param("h_d_id", districtId)
                .param("h_w_id", w_id)
                .param("h_date", new Timestamp(System.currentTimeMillis()))
                .param("h_amount", paymentAmount)
                .param("h_data", h_data)
                .update();
    }

    public record RemoteWork(int customerPartitionId, int customerWarehouseId, int customerDistrictId,
                             float paymentAmount, int paymentWarehouseId, int paymentDistrictId) {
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
