package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.stmts.ddl;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.PgEpoxyTables;
import org.springframework.stereotype.Component;

import java.util.List;


// Due to multi versioning, and PG requires columns referenced to be unique, we have to drop all foreign keys.
@Component
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
public class PgEpoxyDdl implements Ddl {
    //language=PostgreSQL
    static final public String SCHEMA_DDL = "create schema if not exists %s";

    //language=PostgreSQL
    static final public String WH_DDL = """
            CREATE TABLE IF NOT EXISTS %s (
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
            CREATE TABLE IF NOT EXISTS %s (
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
            CREATE TABLE IF NOT EXISTS %s (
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
            CREATE TABLE IF NOT EXISTS %s (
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
            CREATE TABLE IF NOT EXISTS %s (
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
            CREATE TABLE IF NOT EXISTS %s (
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
            CREATE TABLE IF NOT EXISTS %s (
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
            CREATE TABLE IF NOT EXISTS %s (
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
            CREATE TABLE IF NOT EXISTS %s (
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

    private final PgEpoxyTables tables;

    public PgEpoxyDdl(PgEpoxyTables tables) {
        this.tables = tables;
    }

    public String schema() {
        return SCHEMA_DDL.formatted(tables.schema());
    }

    @Override
    public List<String> warehouse(int wId) {
        return withEpoxyIndexes(WH_DDL.formatted(tables.warehouse(wId)), tables.schema(),
                tables.warehouseStripped(wId));
    }

    @Override
    public List<String> item(int wId) {
        return withEpoxyIndexes(ITEM_DDL.formatted(tables.item(wId)), tables.schema(), tables.itemStripped(wId));
    }

    @Override
    public List<String> stock(int wId) {
        return withEpoxyIndexes(ST_DDL.formatted(tables.stock(wId)), tables.schema(), tables.stockStripped(wId));
    }

    @Override
    public List<String> district(int wId) {
        return withEpoxyIndexes(DIST_DDL.formatted(tables.district(wId)), tables.schema(),
                tables.districtStripped(wId));
    }

    @Override
    public List<String> customer(int wId) {
        var stmts = new java.util.ArrayList<>(
                withEpoxyIndexes(CUST_DDL.formatted(tables.customer(wId)), tables.schema(),
                        tables.customerStripped(wId)));
        stmts.add(
                //language=PostgreSQL
                "CREATE INDEX IF NOT EXISTS %s_c_w_id_c_d_id_c_last_c_first_index ON %s (c_w_id, c_d_id, c_last, c_first)".formatted(
                        tables.customerStripped(wId), tables.customer(wId)));
        return stmts;
    }

    @Override
    public List<String> history(int wId) {
        return withEpoxyIndexes(HIST_DDL.formatted(tables.history(wId)), tables.schema(), tables.historyStripped(wId));
    }

    @Override
    public List<String> order(int wId) {
        var stmts = new java.util.ArrayList<>(
                withEpoxyIndexes(ORD_DDL.formatted(tables.order(wId)), tables.schema(), tables.orderStripped(wId)));
        // This is a former unique index. Since Epoxy does not allow unique indexes, we turn it into a regular index, so
        // that write behavior is comparable to baselines.
        stmts.add(
                //language=PostgreSQL
                "create index if not exists %s_o_w_id_o_d_id_o_c_id_o_id_index on %s (o_w_id, o_d_id, o_c_id, o_id)".formatted(
                        tables.orderStripped(wId), tables.order(wId)));
        return stmts;
    }

    @Override
    public List<String> newOrder(int wId) {
        return withEpoxyIndexes(NO_DDL.formatted(tables.newOrder(wId)), tables.schema(), tables.newOrderStripped(wId));
    }

    @Override
    public List<String> orderLine(int wId) {
        var stmts = new java.util.ArrayList<>(withEpoxyIndexes(OL_DDL.formatted(tables.orderLine(wId)), tables.schema(),
                tables.orderLineStripped(wId)));
        stmts.add(
                //language=PostgreSQL
                "create index if not exists %s_ol_o_id_index on %s (ol_o_id)".formatted(tables.orderLineStripped(wId),
                        tables.orderLine(wId)));
        return stmts;
    }

    private List<String> withEpoxyIndexes(String tableDdl, String schema, String strippedTableName) {
        //language=PostgreSQL
        return List.of(tableDdl,
                "create index if not exists %s_apiaryID_index on %s.%s (__apiaryID__)".formatted(strippedTableName,
                        schema, strippedTableName),
                "create index if not exists %s_beginVersion_index on %s.%s (__beginVersion__)".formatted(
                        strippedTableName, schema, strippedTableName),
                "create index if not exists %s_endVersion_index on %s.%s (__endVersion__)".formatted(strippedTableName,
                        schema, strippedTableName));
    }
}
