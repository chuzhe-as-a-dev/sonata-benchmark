package cn.edu.sjtu.se.ipads.sonata.baselines.sonata;

import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("sonata")
@ConditionalOnSonataRole(SonataRole.PG_SERVICE)
public class SonataPgController {
    private final SonataPgService service;

    public SonataPgController(SonataPgService service) {
        this.service = service;
    }

    @PostMapping("/populate-dummy-table/pg")
    public void populateDummyTable() {
        service.populateDummyTable();
    }

}
