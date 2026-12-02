package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table;

import org.springframework.stereotype.Component;

@Component
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
public class PgEpoxyTables extends PgTables {
    @Override
    public String schema() {
        return "tpcc_epoxy";
    }
}
