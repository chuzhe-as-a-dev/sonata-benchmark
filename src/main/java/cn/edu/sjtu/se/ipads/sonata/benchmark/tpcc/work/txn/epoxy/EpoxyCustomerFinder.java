package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Customer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;

public class EpoxyCustomerFinder {
    public final String getCustomerByName;
    public final String getCustomerById;
    private final Tables tables;
    private final JdbcClient jdbcClient;

    public EpoxyCustomerFinder(Tables tables, DataSource dataSource) {
        this.tables = tables;
        this.jdbcClient = JdbcClient.create(dataSource);

        // language=GenericSQL
        getCustomerByName = """
                select *
                  from %s
                 where c_w_id = ?
                   and c_d_id = ?
                   and c_last = ?""";

        // language=GenericSQL
        getCustomerById = """
                select *
                  from %s
                 where c_w_id = ?
                   and c_d_id = ?
                   and c_id = ?""";
    }

    public Customer getCustomer(SecondaryTxnContext secondaryTxnContext, int customerDistrictId,
            int customerWarehouseId) throws Exception {
        int y = Routines.randomNumber(1, 100);

        Customer c;

        if (y <= 60) {
            // 60% lookups by last name
            c = getCustomerByName(secondaryTxnContext, customerWarehouseId, customerDistrictId,
                    Routines.getNonUniformRandomLastNameForRun());
        } else {
            // 40% lookups by customer ID
            c = getCustomerById(secondaryTxnContext, customerWarehouseId, customerDistrictId, Routines.getCustomerId());
        }

        return c;
    }

    private Customer getCustomerByName(SecondaryTxnContext secondaryTxnContext, int c_w_id, int c_d_id,
            String customerLastName) throws Exception {
        var stmt = getCustomerByName.formatted(tables.customer(c_w_id)) + secondaryTxnContext.getFilterClause() +
                   "order by c_first";
        var customers = SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(c_w_id)
                .param(c_d_id)
                .param(customerLastName)
                .params(secondaryTxnContext.getFilterParams())
                .query(Customer.class)
                .list());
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

    private Customer getCustomerById(SecondaryTxnContext secondaryTxnContext, int c_w_id, int c_d_id,
            int c_id) throws Exception {
        var stmt = getCustomerById.formatted(tables.customer(c_w_id)) + secondaryTxnContext.getFilterClause();
        return SecondaryTxnContext.repeatUntilSuccess(() -> jdbcClient.sql(stmt)
                .param(c_w_id)
                .param(c_d_id)
                .param(c_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(Customer.class)
                .single());
    }

}
