package cn.edu.sjtu.se.ipads.sonata.baselines.sonata;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.ControlService;
import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;

import java.util.List;
import java.util.Map;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE;
import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

@Service
@ConditionalOnSonataRole(SonataRole.LOAD_GENERATOR)
public class SonataControlService extends ControlService {
    public void populateDummyTables() throws Exception {
        parallelPost(new LinkedMultiValueMap<>(),
                List.of(Map.entry(MYSQL_SERVICE, "/sonata/populate-dummy-table/mysql"),
                        Map.entry(PG_SERVICE, "/sonata/populate-dummy-table/pg")),
                "populating dummy tables");
    }
}
