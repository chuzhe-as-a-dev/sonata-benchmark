package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.Customer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.CustomerSelector;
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
            int customerWarehouseId, CustomerSelector selector) {
        return switch (selector.kind()) {
            case ID -> getCustomerById(secondaryTxnContext, customerWarehouseId, customerDistrictId, selector.id());
            case LAST_NAME -> getCustomerByName(secondaryTxnContext, customerWarehouseId, customerDistrictId,
                    selector.lastName());
        };
    }

    private Customer getCustomerByName(SecondaryTxnContext secondaryTxnContext, int c_w_id, int c_d_id,
            String customerLastName) {
        var stmt = getCustomerByName.formatted(tables.customer(c_w_id)) + secondaryTxnContext.getFilterClause() +
                   "order by c_first";
        var customers = jdbcClient.sql(stmt)
                .param(c_w_id)
                .param(c_d_id)
                .param(customerLastName)
                .params(secondaryTxnContext.getFilterParams())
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

    private Customer getCustomerById(SecondaryTxnContext secondaryTxnContext, int c_w_id, int c_d_id,
            int c_id) {
        var stmt = getCustomerById.formatted(tables.customer(c_w_id)) + secondaryTxnContext.getFilterClause();
        return jdbcClient.sql(stmt)
                .param(c_w_id)
                .param(c_d_id)
                .param(c_id)
                .params(secondaryTxnContext.getFilterParams())
                .query(Customer.class)
                .single();
    }

}
