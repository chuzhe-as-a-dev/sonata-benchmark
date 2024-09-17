package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.ddl;

import org.springframework.stereotype.Component;

import java.util.List;


// Due to multi versioning, and PG requires columns referenced to be unique, we have to drop all foreign keys.
@Component
public class PgEpoxyDdl implements Ddl {
    //language=PostgreSQL
    static final public String SCHEMA_DDL = "create schema if not exists tpcc";

    //language=PostgreSQL
    static final public String WH_DDL = """
            CREATE TABLE IF NOT EXISTS tpcc.warehouse_epoxy_%d (
                __apiaryID__     text not null,
                __beginVersion__ bigint not null,
                __endVersion__   bigint not null,
                w_id       int            NOT NULL,
                w_ytd      decimal(12, 2) NOT NULL,
                w_tax      decimal(4, 4)  NOT NULL,
                w_name     varchar(10)    NOT NULL,
                w_street_1 varchar(20)    NOT NULL,
                w_street_2 varchar(20)    NOT NULL,
                w_city     varchar(20)    NOT NULL,
                w_state    char(2)        NOT NULL,
                w_zip      char(9)        NOT NULL,
                PRIMARY KEY (w_id, __beginVersion__)
            )""";

    //language=PostgreSQL
    static final public String ITEM_DDL = """
            CREATE TABLE IF NOT EXISTS tpcc.item_epoxy_%d (
                __apiaryID__     text not null,
                __beginVersion__ bigint not null,
                __endVersion__   bigint not null,
                i_id    int           NOT NULL,
                i_name  varchar(24)   NOT NULL,
                i_price decimal(5, 2) NOT NULL,
                i_data  varchar(50)   NOT NULL,
                i_im_id int           NOT NULL,
                PRIMARY KEY (i_id, __beginVersion__)
            )""";

    //language=PostgreSQL
    static final public String ST_DDL = """
            CREATE TABLE IF NOT EXISTS tpcc.stock_epoxy_%d (
                __apiaryID__     text not null,
                __beginVersion__ bigint not null,
                __endVersion__   bigint not null,
                s_w_id       int           NOT NULL,
                s_i_id       int           NOT NULL,
                s_quantity   int           NOT NULL,
                s_ytd        decimal(8, 2) NOT NULL,
                s_order_cnt  int           NOT NULL,
                s_remote_cnt int           NOT NULL,
                s_data       varchar(50)   NOT NULL,
                s_dist_01    char(24)      NOT NULL,
                s_dist_02    char(24)      NOT NULL,
                s_dist_03    char(24)      NOT NULL,
                s_dist_04    char(24)      NOT NULL,
                s_dist_05    char(24)      NOT NULL,
                s_dist_06    char(24)      NOT NULL,
                s_dist_07    char(24)      NOT NULL,
                s_dist_08    char(24)      NOT NULL,
                s_dist_09    char(24)      NOT NULL,
                s_dist_10    char(24)      NOT NULL,
                PRIMARY KEY (s_w_id, s_i_id, __beginVersion__)
            )""";

    //language=PostgreSQL
    static final public String DIST_DDL = """
            CREATE TABLE IF NOT EXISTS tpcc.district_epoxy_%d (
                __apiaryID__     text not null,
                __beginVersion__ bigint not null,
                __endVersion__   bigint not null,
                d_w_id      int            NOT NULL,
                d_id        int            NOT NULL,
                d_ytd       decimal(12, 2) NOT NULL,
                d_tax       decimal(4, 4)  NOT NULL,
                d_next_o_id int            NOT NULL,
                d_name      varchar(10)    NOT NULL,
                d_street_1  varchar(20)    NOT NULL,
                d_street_2  varchar(20)    NOT NULL,
                d_city      varchar(20)    NOT NULL,
                d_state     char(2)        NOT NULL,
                d_zip       char(9)        NOT NULL,
                PRIMARY KEY (d_w_id, d_id, __beginVersion__)
            )""";

    //language=PostgreSQL
    static final public String CUST_DDL = """
            CREATE TABLE IF NOT EXISTS tpcc.customer_epoxy_%d (
                __apiaryID__     text not null,
                __beginVersion__ bigint not null,
                __endVersion__   bigint not null,
                c_w_id         int            NOT NULL,
                c_d_id         int            NOT NULL,
                c_id           int            NOT NULL,
                c_discount     decimal(4, 4)  NOT NULL,
                c_credit       char(2)        NOT NULL,
                c_last         varchar(16)    NOT NULL,
                c_first        varchar(16)    NOT NULL,
                c_credit_lim   decimal(12, 2) NOT NULL,
                c_balance      decimal(12, 2) NOT NULL,
                c_ytd_payment  float          NOT NULL,
                c_payment_cnt  int            NOT NULL,
                c_delivery_cnt int            NOT NULL,
                c_street_1     varchar(20)    NOT NULL,
                c_street_2     varchar(20)    NOT NULL,
                c_city         varchar(20)    NOT NULL,
                c_state        char(2)        NOT NULL,
                c_zip          char(9)        NOT NULL,
                c_phone        char(16)       NOT NULL,
                c_since        timestamp      NOT NULL DEFAULT CURRENT_TIMESTAMP,
                c_middle       char(2)        NOT NULL,
                c_data         varchar(500)   NOT NULL,
                PRIMARY KEY (c_w_id, c_d_id, c_id, __beginVersion__)
            )""";

    // Sometimes customers place orders at non-home warehouses, and histories could either colocate with the customer or
    // the warehouse. So we dropped the reference to customer table.
    //language=PostgreSQL
    static final public String HIST_DDL = """
            CREATE TABLE IF NOT EXISTS tpcc.history_epoxy_%d (
                __apiaryID__     text not null,
                __beginVersion__ bigint not null,
                __endVersion__   bigint not null,
                h_c_id   int           NOT NULL,
                h_c_d_id int           NOT NULL,
                h_c_w_id int           NOT NULL,
                h_d_id   int           NOT NULL,
                h_w_id   int           NOT NULL,
                h_date   timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,
                h_amount decimal(6, 2) NOT NULL,
                h_data   varchar(24)   NOT NULL
            )""";

    //language=PostgreSQL
    static final public String ORD_DDL = """
            CREATE TABLE IF NOT EXISTS tpcc.order_epoxy_%d (
                __apiaryID__     text not null,
                __beginVersion__ bigint not null,
                __endVersion__   bigint not null,
                o_w_id       int       NOT NULL,
                o_d_id       int       NOT NULL,
                o_id         int       NOT NULL,
                o_c_id       int       NOT NULL,
                o_carrier_id int                DEFAULT NULL,
                o_ol_cnt     int       NOT NULL,
                o_all_local  int       NOT NULL,
                o_entry_d    timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (o_w_id, o_d_id, o_id, __beginVersion__)
            )""";

    //language=PostgreSQL
    static final public String NO_DDL = """
            CREATE TABLE IF NOT EXISTS tpcc.new_order_epoxy_%d (
                __apiaryID__     text not null,
                __beginVersion__ bigint not null,
                __endVersion__   bigint not null,
                no_w_id int NOT NULL,
                no_d_id int NOT NULL,
                no_o_id int NOT NULL,
                PRIMARY KEY (no_w_id, no_d_id, no_o_id, __beginVersion__)
            )""";

    //language=PostgreSQL
    static final public String OL_DDL = """
            CREATE TABLE IF NOT EXISTS tpcc.order_line_epoxy_%d (
                __apiaryID__     text not null,
                __beginVersion__ bigint not null,
                __endVersion__   bigint not null,
                ol_w_id        int           NOT NULL,
                ol_d_id        int           NOT NULL,
                ol_o_id        int           NOT NULL,
                ol_number      int           NOT NULL,
                ol_i_id        int           NOT NULL,
                ol_delivery_d  timestamp     NULL DEFAULT NULL,
                ol_amount      decimal(6, 2) NOT NULL,
                ol_supply_w_id int           NOT NULL,
                ol_quantity    decimal(6,2)  NOT NULL,
                ol_dist_info   char(24)      NOT NULL,
                PRIMARY KEY (ol_w_id, ol_d_id, ol_o_id, ol_number, __beginVersion__)
            )""";

    //language=PostgreSQL
    static final public String CUST_IDX_DDL = "CREATE INDEX IF NOT EXISTS customer_epoxy_%d_c_w_id_c_d_id_c_last_c_first_index ON tpcc.customer_epoxy_%d (c_w_id, c_d_id, c_last, c_first)";

    @Override
    public List<String> warehouse(int wId) {
        return withEpoxyIndexes(WH_DDL.formatted(wId), "tpcc", "warehouse_epoxy_%d".formatted(wId));
    }

    @Override
    public List<String> item(int wId) {
        return withEpoxyIndexes(ITEM_DDL.formatted(wId), "tpcc", "item_epoxy_%d".formatted(wId));
    }

    @Override
    public List<String> stock(int wId) {
        return withEpoxyIndexes(ST_DDL.formatted(wId), "tpcc", "stock_epoxy_%d".formatted(wId));
    }

    @Override
    public List<String> district(int wId) {
        return withEpoxyIndexes(DIST_DDL.formatted(wId), "tpcc", "district_epoxy_%d".formatted(wId));
    }

    @Override
    public List<String> customer(int wId) {
        var stmts = new java.util.ArrayList<>(
                withEpoxyIndexes(CUST_DDL.formatted(wId), "tpcc", "customer_epoxy_%d".formatted(wId)));
        stmts.add(CUST_IDX_DDL.formatted(wId, wId));
        return stmts;
    }

    @Override
    public List<String> history(int wId) {
        return withEpoxyIndexes(HIST_DDL.formatted(wId), "tpcc", "history_epoxy_%d".formatted(wId));
    }

    @Override
    public List<String> order(int wId) {
        var stmts = new java.util.ArrayList<>(
                withEpoxyIndexes(ORD_DDL.formatted(wId), "tpcc", "order_epoxy_%d".formatted(wId)));
        // This is a former unique index. Since Epoxy does not allow unique indexes, we turn it into a regular index, so
        // that write behavior is comparable to baselines.
        stmts.add(
                "create index if not exists order_epoxy_%d_o_w_id_o_d_id_o_c_id_o_id_index on tpcc.order_epoxy_%d (o_w_id, o_d_id, o_c_id, o_id)".formatted(
                        wId, wId));
        return stmts;
    }

    @Override
    public List<String> newOrder(int wId) {
        return withEpoxyIndexes(NO_DDL.formatted(wId), "tpcc", "new_order_epoxy_%d".formatted(wId));
    }

    @Override
    public List<String> orderLine(int wId) {
        var stmts = new java.util.ArrayList<>(
                withEpoxyIndexes(OL_DDL.formatted(wId), "tpcc", "order_line_epoxy_%d".formatted(wId)));
        stmts.add(
                "create index if not exists order_line_epoxy_%d_ol_o_id_index on tpcc.order_line_epoxy_%d (ol_o_id)".formatted(
                        wId, wId));
        return stmts;
    }

    private List<String> withEpoxyIndexes(String tableDdl, String schema, String table) {
        return List.of(tableDdl,
                "create index if not exists %s_apiaryID_index on %s.%s (__apiaryID__)".formatted(table, schema, table),
                "create index if not exists %s_beginVersion_index on %s.%s (__beginVersion__)".formatted(table, schema,
                        table),
                "create index if not exists %s_endVersion_index on %s.%s (__endVersion__)".formatted(table, schema,
                        table));
    }
}
