package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Statements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;

public abstract class BaseLoader {
    protected final JdbcClient jdbcClient;
    protected final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    protected final Statements statements;

    public BaseLoader(DataSource DataSource, Statements statements) {
        this.jdbcClient = JdbcClient.create(DataSource);
        this.namedParameterJdbcTemplate = new NamedParameterJdbcTemplate(DataSource);
        this.statements = statements;
    }

    public void init(int whCount) {
        preInit();

        jdbcClient.sql(statements.warehouseDdl()).update();
        jdbcClient.sql(statements.itemDdl()).update();
        jdbcClient.sql(statements.stockDdl()).update();
        jdbcClient.sql(statements.districtDdl()).update();
        jdbcClient.sql(statements.customerDdl()).update();
        jdbcClient.sql(statements.historyDdl()).update();
        jdbcClient.sql(statements.orderDdl()).update();
        jdbcClient.sql(statements.newOrderDdl()).update();
        jdbcClient.sql(statements.orderLineDdl()).update();

        initCustomerIndex();

        Logger logger = LoggerFactory.getLogger(getClass());

        logger.info("Initializing item table");
        initItems();
        logger.info("Initializing warehouse table");
        initWarehouses(whCount);
        logger.info("Initializing stock table");
        initStocks(whCount);
        logger.info("Initializing district table");
        initDistricts(whCount);
        logger.info("Initializing customer table");
        initCustomers(whCount);
        logger.info("Initializing history table");
        initHistories(whCount);
        logger.info("Initializing order table");
        initOrders(whCount);
        logger.info("Initializing new order table");
        initNewOrders(whCount);
        logger.info("Initializing order line table");
        initOrderLines(whCount);

        // GC here because many small objects are created, especially at 1st init or when wh count increases.
        logger.info("GC-ing");
        System.gc();
    }

    protected void preInit() {
    }

    protected abstract void initCustomerIndex();

    protected abstract void initItems();

    protected abstract void initWarehouses(int whCount);

    protected abstract void initStocks(int whCount);

    protected abstract void initDistricts(int whCount);

    protected abstract void initCustomers(int whCount);

    protected abstract void initHistories(int whCount);

    protected abstract void initOrders(int whCount);

    protected abstract void initNewOrders(int whCount);

    protected abstract void initOrderLines(int whCount);
}
