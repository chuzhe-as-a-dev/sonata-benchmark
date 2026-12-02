package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.ControlService;
import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.*;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE;
import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

@Service
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.LOAD_GENERATOR)
@Slf4j
public class MicroControlService extends ControlService {

    public void init(int tables, int tableSize, boolean drop, Mode mode) throws Exception {
        log.info("Initializing micro benchmark database with {} tables of size {} for mode {}", tables, tableSize, mode);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("tableSize", String.valueOf(tableSize));
        params.add("tables", String.valueOf(tables));
        params.add("drop", String.valueOf(drop));

        String mysqlUri, pgUri;
        if (mode == Mode.EPOXY) {
            mysqlUri = "/micro/epoxy/mysql/control/init";
            pgUri = "/micro/epoxy/pg/control/init";
        } else if (mode == Mode.SCALAR) {
            mysqlUri = "/micro/scalar/mysql/control/init";
            pgUri = "/micro/scalar/pg/control/init";
        } else {
            mysqlUri = "/micro/jdbc/mysql/control/init";
            pgUri = "/micro/jdbc/pg/control/init";
        }

        List<Map.Entry<SonataRole, String>> targets = new ArrayList<>();
        targets.add(Map.entry(MYSQL_SERVICE, mysqlUri));
        targets.add(Map.entry(PG_SERVICE, pgUri));
        if (mode == Mode.EPOXY) {
            targets.add(Map.entry(PG_SERVICE, "/micro/jdbc/pg/control/init"));
        }

        parallelPost(params, targets, "loading micro benchmark database");
    }

    public void restore(int tables, int tableSize, Mode mode) throws Exception {
        if (mode != Mode.SCALAR) {
            throw new IllegalArgumentException("Micro restore is only implemented for SCALAR");
        }
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("tableSize", String.valueOf(tableSize));
        params.add("tables", String.valueOf(tables));

        List<Map.Entry<SonataRole, String>> targets = new ArrayList<>();
        targets.add(Map.entry(MYSQL_SERVICE, "/micro/scalar/mysql/control/restore"));
        targets.add(Map.entry(PG_SERVICE, "/micro/scalar/pg/control/restore"));

        parallelPost(params, targets, "restoring micro benchmark database");
    }

    public void dump(int tables, int tableSize, Mode mode) throws Exception {
        if (mode != Mode.SCALAR) {
            throw new IllegalArgumentException("Micro dump is only implemented for SCALAR");
        }
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("tableSize", String.valueOf(tableSize));
        params.add("tables", String.valueOf(tables));

        List<Map.Entry<SonataRole, String>> targets = new ArrayList<>();
        targets.add(Map.entry(MYSQL_SERVICE, "/micro/scalar/mysql/control/dump"));
        targets.add(Map.entry(PG_SERVICE, "/micro/scalar/pg/control/dump"));

        parallelPost(params, targets, "dumping micro benchmark database");
    }

    public void resetAndDumpIfNotRestorable(int tables, int tableSize, Mode mode) throws Exception {
        if (mode != Mode.SCALAR) {
            throw new IllegalArgumentException(
                    "Micro reset-and-dump-if-not-restorable is only implemented for SCALAR");
        }
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("tableSize", String.valueOf(tableSize));
        params.add("tables", String.valueOf(tables));

        List<Map.Entry<SonataRole, String>> targets = new ArrayList<>();
        targets.add(Map.entry(MYSQL_SERVICE,
                "/micro/scalar/mysql/control/reset-and-dump-if-not-restorable"));
        targets.add(Map.entry(PG_SERVICE,
                "/micro/scalar/pg/control/reset-and-dump-if-not-restorable"));

        parallelPost(params, targets, "preparing micro benchmark database");
    }

}
