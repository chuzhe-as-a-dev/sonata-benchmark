package cn.edu.sjtu.se.ipads.sonata.baselines.sonata;

import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("sonata")
@ConditionalOnSonataRole(SonataRole.MYSQL_SERVICE)
public class SonataMysqlController {
    private final SonataMysqlService service;

    public SonataMysqlController(SonataMysqlService service) {
        this.service = service;
    }

    @PostMapping("/populate-dummy-table/mysql")
    public void populateDummyTable() {
        service.populateDummyTable();
    }

}
