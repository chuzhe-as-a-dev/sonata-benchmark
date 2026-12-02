package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.ControlService;
import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.*;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE;
import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

@Service
@Slf4j
@ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.LOAD_GENERATOR)
public class TpccControlService extends ControlService {
    private static final int DEFAULT_SCALAR_LOAD_CONCURRENCY = 32;

    public void init(int warehouses, boolean clearHistories, Optional<Boolean> skipItemLoad,
            Optional<Integer> concurrency, Mode mode) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));
        params.add("clearHistories", String.valueOf(clearHistories));
        if (mode == Mode.SCALAR) {
            params.add("skipItemLoad", String.valueOf(skipItemLoad.orElse(false)));
            params.add("concurrency", String.valueOf(concurrency.orElse(DEFAULT_SCALAR_LOAD_CONCURRENCY)));
        }

        List<Map.Entry<SonataRole, String>> targets = new ArrayList<>();
        if (mode == Mode.EPOXY) {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/epoxy/mysql/control/init"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/epoxy/pg/control/init"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/jdbc/pg/control/init"));
        } else if (mode == Mode.SCALAR) {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/scalar/mysql/control/init"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/scalar/pg/control/init"));
        } else {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/jdbc/mysql/control/init"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/jdbc/pg/control/init"));
        }
        parallelPost(params, targets, "loading TPC-C databases");
    }

    public void restore(int warehouses, Mode mode) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));

        List<Map.Entry<SonataRole, String>> targets = new ArrayList<>();
        if (mode == Mode.EPOXY) {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/epoxy/mysql/control/restore"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/epoxy/pg/control/restore"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/jdbc/pg/control/restore"));
        } else if (mode == Mode.SCALAR) {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/scalar/mysql/control/restore"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/scalar/pg/control/restore"));
        } else {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/jdbc/mysql/control/restore"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/jdbc/pg/control/restore"));
        }

        parallelPost(params, targets, "restoring TPC-C databases");
    }

    public void dump(int warehouses, Mode mode) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));

        List<Map.Entry<SonataRole, String>> targets = new ArrayList<>();
        if (mode == Mode.EPOXY) {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/epoxy/mysql/control/dump"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/epoxy/pg/control/dump"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/jdbc/pg/control/dump"));
        } else if (mode == Mode.SCALAR) {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/scalar/mysql/control/dump"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/scalar/pg/control/dump"));
        } else {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/jdbc/mysql/control/dump"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/jdbc/pg/control/dump"));
        }

        parallelPost(params, targets, "dumping TPC-C databases");
    }

    public void dropTables(int warehouses, Mode mode) {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));

        if (mode == Mode.EPOXY) {
            post(MYSQL_SERVICE, "/tpcc/epoxy/mysql/control/drop-tables", params);
            post(PG_SERVICE, "/tpcc/epoxy/pg/control/drop-tables", params);
            post(PG_SERVICE, "/tpcc/jdbc/pg/control/drop-tables", params);
        } else if (mode == Mode.SCALAR) {
            post(MYSQL_SERVICE, "/tpcc/scalar/mysql/control/drop-tables", params);
            post(PG_SERVICE, "/tpcc/scalar/pg/control/drop-tables", params);
        } else {
            post(MYSQL_SERVICE, "/tpcc/jdbc/mysql/control/drop-tables", params);
            post(PG_SERVICE, "/tpcc/jdbc/pg/control/drop-tables", params);
        }
    }

    public void resetAndDump(int warehouses, Optional<Boolean> skipItemLoad, Optional<Integer> concurrency,
            Mode mode) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));
        if (mode == Mode.SCALAR) {
            params.add("skipItemLoad", String.valueOf(skipItemLoad.orElse(false)));
            params.add("concurrency", String.valueOf(concurrency.orElse(DEFAULT_SCALAR_LOAD_CONCURRENCY)));
        }

        List<Map.Entry<SonataRole, String>> targets = new ArrayList<>();
        if (mode == Mode.EPOXY) {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/epoxy/mysql/control/reset-and-dump"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/epoxy/pg/control/reset-and-dump"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/jdbc/pg/control/reset-and-dump"));
        } else if (mode == Mode.SCALAR) {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/scalar/mysql/control/reset-and-dump"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/scalar/pg/control/reset-and-dump"));
        } else {
            targets.add(Map.entry(MYSQL_SERVICE, "/tpcc/jdbc/mysql/control/reset-and-dump"));
            targets.add(Map.entry(PG_SERVICE, "/tpcc/jdbc/pg/control/reset-and-dump"));
        }

        parallelPost(params, targets, "resetting and dumping TPC-C databases");
    }

    public void resetAndDumpIfNotRestorable(int warehouses, Optional<Boolean> skipItemLoad,
            Optional<Integer> concurrency, Mode mode) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));
        if (mode == Mode.SCALAR) {
            params.add("skipItemLoad", String.valueOf(skipItemLoad.orElse(false)));
            params.add("concurrency", String.valueOf(concurrency.orElse(DEFAULT_SCALAR_LOAD_CONCURRENCY)));
        }

        List<Map.Entry<SonataRole, String>> targets = new ArrayList<>();
        if (mode == Mode.EPOXY) {
            targets.add(Map.entry(MYSQL_SERVICE,
                    "/tpcc/epoxy/mysql/control/reset-and-dump-if-not-restorable"));
            targets.add(Map.entry(PG_SERVICE,
                    "/tpcc/epoxy/pg/control/reset-and-dump-if-not-restorable"));
            targets.add(Map.entry(PG_SERVICE,
                    "/tpcc/jdbc/pg/control/reset-and-dump-if-not-restorable"));
        } else if (mode == Mode.SCALAR) {
            targets.add(Map.entry(MYSQL_SERVICE,
                    "/tpcc/scalar/mysql/control/reset-and-dump-if-not-restorable"));
            targets.add(Map.entry(PG_SERVICE,
                    "/tpcc/scalar/pg/control/reset-and-dump-if-not-restorable"));
        } else {
            targets.add(Map.entry(MYSQL_SERVICE,
                    "/tpcc/jdbc/mysql/control/reset-and-dump-if-not-restorable"));
            targets.add(Map.entry(PG_SERVICE,
                    "/tpcc/jdbc/pg/control/reset-and-dump-if-not-restorable"));
        }

        parallelPost(params, targets, "preparing TPC-C databases");
    }

}
