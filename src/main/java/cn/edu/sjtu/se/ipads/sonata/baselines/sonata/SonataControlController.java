package cn.edu.sjtu.se.ipads.sonata.baselines.sonata;

import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("sonata")
@ConditionalOnSonataRole(SonataRole.LOAD_GENERATOR)
public class SonataControlController {
    private final SonataControlService service;

    public SonataControlController(SonataControlService service) {
        this.service = service;
    }

    @PostMapping("/populate-dummy-tables")
    public void populateDummyTables() throws Exception {
        service.populateDummyTables();
    }
}
