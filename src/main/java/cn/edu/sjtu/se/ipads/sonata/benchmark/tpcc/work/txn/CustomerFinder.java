package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;

public class CustomerFinder {
    public final String getCustomerByName;
    public final String getCustomerById;
    private final Tables tables;
    private final JdbcClient jdbcClient;

    public CustomerFinder(Tables tables, DataSource dataSource) {
        this.tables = tables;
        this.jdbcClient = JdbcClient.create(dataSource);

        // language=GenericSQL
        getCustomerByName = """
                select c_first, c_middle, c_id, c_street_1, c_street_2, c_city,
                       c_state, c_zip, c_phone, c_credit, c_credit_lim, c_discount,
                       c_balance, c_ytd_payment, c_payment_cnt, c_since
                  from %s
                 where c_w_id = :c_w_id
                   and c_d_id = :c_d_id
                   and c_last = :c_last
                 order by c_first""";

        // language=GenericSQL
        getCustomerById = """
                select c_first, c_middle, c_last, c_street_1, c_street_2,
                       c_city, c_state, c_zip, c_phone, c_credit, c_credit_lim,
                       c_discount, c_balance, c_ytd_payment, c_payment_cnt, c_since
                  from %s
                 where c_w_id = :c_w_id
                   and c_d_id = :c_d_id
                   and c_id = :c_id""";
    }

    public Customer getCustomer(int customerDistrictId, int customerWarehouseId) {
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

        return c;
    }

    private Customer getCustomerByName(int c_w_id, int c_d_id, String customerLastName) {
        var customers = jdbcClient.sql(getCustomerByName.formatted(tables.customer(c_w_id)))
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
        var customer = jdbcClient.sql(getCustomerById.formatted(tables.customer(c_w_id)))
                .param("c_w_id", c_w_id)
                .param("c_d_id", c_d_id)
                .param("c_id", c_id)
                .query(Customer.class)
                .single();
        customer.c_id = c_id;
        return customer;
    }

    public static class Customer {
        public int c_id;
        public int c_payment_cnt;
        public float c_balance;
        public float c_ytd_payment;
        public String c_credit;
        public String c_data;
    }
}
