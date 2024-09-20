package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table;

import org.springframework.stereotype.Component;

@Component
public class PgEpoxyTables extends PgTables {
    @Override
    public String schema() {
        return "tpcc_epoxy";
    }
}
