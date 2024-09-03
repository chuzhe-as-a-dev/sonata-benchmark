package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Tables;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.*;
import java.util.function.Function;

public class Payment extends Transaction {
    public static class Customer {
        public int c_id;
        public int c_payment_cnt;
        public float c_balance;
        public float c_ytd_payment;
        public String c_credit;
        public String c_data;
    }

    public record RemoteWork(int customerWarehouseId, int customerDistrictId, float paymentAmount,
                             int paymentWarehouseId, int paymentDistrictId) {
    }

    // language=GenericSQL
    public String updateWarehouse = """
            update %s
               set w_ytd = w_ytd + :amount
             where w_id = :w_id""".formatted(tables.warehouse());

    // language=GenericSQL
    public String getWarehouse = """
            select w_street_1, w_street_2, w_city, w_state, w_zip, w_name
              from %s
             where w_id = :w_id""".formatted(tables.warehouse());

    // language=GenericSQL
    public String updateDistrict = """
            update %s
               set d_ytd = d_ytd + :amount
             where d_w_id = :d_w_id
               and d_id = :d_id""".formatted(tables.district());

    // language=GenericSQL
    public String getDistrict = """
            select d_street_1, d_street_2, d_city, d_state, d_zip, d_name
              from %s
             where d_w_id = :d_w_id
               and d_id = :d_id""".formatted(tables.district());

    // language=GenericSQL
    public String getCustomerByName = """
            select c_first, c_middle, c_id, c_street_1, c_street_2, c_city,
                   c_state, c_zip, c_phone, c_credit, c_credit_lim, c_discount,
                   c_balance, c_ytd_payment, c_payment_cnt, c_since
              from %s
             where c_w_id = :c_w_id
               and c_d_id = :c_d_id
               and c_last = :c_last
             order by c_first""".formatted(tables.customer());

    // language=GenericSQL
    public String getCustomerById = """
            select c_first, c_middle, c_last, c_street_1, c_street_2,
                   c_city, c_state, c_zip, c_phone, c_credit, c_credit_lim,
                   c_discount, c_balance, c_ytd_payment, c_payment_cnt, c_since
              from %s
             where c_w_id = :c_w_id
               and c_d_id = :c_d_id
               and c_id = :c_id""".formatted(tables.customer());

    // language=GenericSQL
    public String getCustomerData = """
            select c_data
              from %s
             where c_w_id = :c_w_id
               and c_d_id = :c_d_id
               and c_id = :c_id""".formatted(tables.customer());

    // language=GenericSQL
    public String updateCustomerWithData = """
            update %s
               set c_balance = :c_balance,
                   c_ytd_payment = :c_ytd_payment,
                   c_payment_cnt = :c_payment_cnt,
                   c_data = :c_data
             where c_w_id = :c_w_id
               and c_d_id = :c_d_id
               and c_id = :c_id""".formatted(tables.customer());

    // language=GenericSQL
    public String updateCustomer = """
            update %s
               set c_balance = :c_balance,
                   c_ytd_payment = :c_ytd_payment,
                   c_payment_cnt = :c_payment_cnt
             where c_w_id = :c_w_id
               and c_d_id = :c_d_id
               and c_id = :c_id""".formatted(tables.customer());

    // language=GenericSQL
    public String insertHistory = """
            insert into %s (h_c_d_id, h_c_w_id, h_c_id, h_d_id, h_w_id, h_date, h_amount, h_data)
            values (:h_c_d_id, :h_c_w_id, :h_c_id, :h_d_id, :h_w_id, :h_date, :h_amount, :h_data)""".formatted(
            tables.history());

    public Payment(Tables tables, DataSource dataSource) {
        super(tables, dataSource);
    }

    public void run(Distribution dist, Function<RemoteWork, Customer> remoter) {
        int warehouseId = dist.warehouseId();
        int districtId = Routines.randomNumber(dist.districtLowerId(), dist.districtUpperId());
        float paymentAmount = (float) (Routines.randomNumber(100, 500000) / 100.0);

        updateWarehouse(warehouseId, paymentAmount);
        String warehouseName = getWarehouseReturningName(warehouseId);
        updateDistrict(warehouseId, districtId, paymentAmount);
        String districtName = getDistrict(warehouseId, districtId);

        int x = Routines.randomNumber(1, 100);  // same x!
        int customerDistrictId = getCustomerDistrictId(districtId, x);
        int customerWarehouseId = getCustomerWarehouseId(warehouseId, dist.numWarehouses(), x);

        Customer customer;
        if (customerWarehouseId != warehouseId) {
            var work = new RemoteWork(customerWarehouseId, customerDistrictId, paymentAmount, warehouseId, districtId);
            customer = remoter.apply(work);
            if (customer == null) {
                throw new GlobalTransactionAbort("Payment abort due to remote customer failure");
            }
        } else {
            customer = handleCustomer(customerWarehouseId, customerDistrictId, paymentAmount, warehouseId, districtId);
        }

        insertHistory(warehouseId, districtId, customerDistrictId, customerWarehouseId, paymentAmount, warehouseName,
                districtName, customer.c_id);
    }

    public Customer handleCustomer(int customerWarehouseId, int customerDistrictId, float paymentAmount,
                                   int paymentWarehouseId, int paymentDistrictId) {
        Customer customer = getCustomer(customerDistrictId, customerWarehouseId, paymentAmount);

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

    private void updateWarehouse(int w_id, float paymentAmount) {
        int result = jdbcClient.sql(updateWarehouse)
                .param("amount", BigDecimal.valueOf(paymentAmount))
                .param("w_id", w_id)
                .update();
        if (result == 0) {
            throw new RuntimeException("Warehouse w_id=" + w_id + " not found!");
        }
    }

    private String getWarehouseReturningName(int w_id) {
        var row = jdbcClient.sql(getWarehouse).param("w_id", w_id).query().singleRow();
        return (String) row.get("w_name");
    }

    private void updateDistrict(int w_id, int districtId, float paymentAmount) {
        jdbcClient.sql(updateDistrict)
                .param("amount", BigDecimal.valueOf(paymentAmount))
                .param("d_w_id", w_id)
                .param("d_id", districtId)
                .update();
    }

    private String getDistrict(int w_id, int districtId) {
        var row = jdbcClient.sql(getDistrict).param("d_w_id", w_id).param("d_id", districtId).query().singleRow();
        return (String) row.get("d_name");
    }

    private Customer getCustomer(int customerDistrictId, int customerWarehouseId, float paymentAmount) {
        int y = Routines.randomNumber(1, 100);

        Customer c;

        if (y <= 60) {
            // 60% lookups by last name
            c = getCustomerByName(customerWarehouseId, customerDistrictId,
                    Routines.getNonUniformRandomLastNameForRun());
        } else {
            // 40% lookups by customer ID
            c = getCustomerById(customerWarehouseId, customerDistrictId, Routines.getCustomerId());
        }

        c.c_balance -= paymentAmount;
        c.c_ytd_payment += paymentAmount;
        c.c_payment_cnt += 1;

        return c;
    }

    // attention this code is repeated in other transacitons... ok for now to allow for separate statements.
    private Customer getCustomerByName(int c_w_id, int c_d_id, String customerLastName) {
        var customers = jdbcClient.sql(getCustomerByName)
                .param("c_w_id", c_w_id)
                .param("c_d_id", c_d_id)
                .param("c_last", customerLastName)
                .query(Customer.class)
                .list();
        if (customers.isEmpty()) {
            throw new RuntimeException(
                    "Customer c_last=" + customerLastName + " c_d_id=" + c_d_id + " c_w_id=" + c_w_id + " not found!");
        }

        // TPC-C 2.5.2.2: Position n / 2 rounded up to the next integer, but that counts starting from 1.
        int index = customers.size() / 2;
        if (customers.size() % 2 == 0) {
            index -= 1;
        }
        return customers.get(index);
    }

    // attention duplicated code across trans... ok for now to maintain separate prepared statements
    private Customer getCustomerById(int c_w_id, int c_d_id, int c_id) {
        var customer = jdbcClient.sql(getCustomerById)
                .param("c_w_id", c_w_id)
                .param("c_d_id", c_d_id)
                .param("c_id", c_id)
                .query(Customer.class)
                .single();
        customer.c_id = c_id;
        return customer;
    }

    private String getCData(int w_id, int districtId, int customerDistrictId, int customerWarehouseId,
                            float paymentAmount, Customer c) {
        String c_data = jdbcClient.sql(getCustomerData)
                .param("c_w_id", customerWarehouseId)
                .param("c_d_id", customerDistrictId)
                .param("c_id", c.c_id)
                .query(String.class)
                .single();

        c_data = c.c_id + " " + customerDistrictId + " " + customerWarehouseId + " " + districtId + " " + w_id + " " + paymentAmount + " | " + c_data;
        if (c_data.length() > 500) {
            c_data = c_data.substring(0, 500);
        }

        return c_data;
    }

    private void updateBalanceCData(int customerDistrictId, int customerWarehouseId, Customer c) {
        int result = jdbcClient.sql(updateCustomerWithData)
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
                    "Error in PYMNT Txn updating Customer c_id=" + c.c_id + " c_w_id=" + customerWarehouseId + " c_d_id=" + customerDistrictId);
        }
    }

    private void updateBalance(int customerDistrictId, int customerWarehouseId, Customer c) {
        int result = jdbcClient.sql(updateCustomer)
                .param("c_balance", c.c_balance)
                .param("c_ytd_payment", c.c_ytd_payment)
                .param("c_payment_cnt", c.c_payment_cnt)
                .param("c_w_id", customerWarehouseId)
                .param("c_d_id", customerDistrictId)
                .param("c_id", c.c_id)
                .update();

        if (result == 0) {
            throw new RuntimeException(
                    "C_ID=" + c.c_id + " C_W_ID=" + customerWarehouseId + " C_D_ID=" + customerDistrictId + " not found!");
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

        jdbcClient.sql(insertHistory)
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
}
