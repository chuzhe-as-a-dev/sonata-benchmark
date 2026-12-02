package cn.edu.sjtu.se.ipads.sonata.baselines.scalar;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@SuppressWarnings("unused")
public class ScalarController {

    private final ScalarService service;

    public ScalarController(ScalarService service) {
        this.service = service;
    }

    @PostMapping("/prepare")
    public boolean prepare(@RequestBody String txnId) {
        return service.prepare(txnId);
    }

    @PostMapping("/validate")
    public boolean validate(@RequestBody String txnId) {
        return service.validate(txnId);
    }

    @PostMapping("/commit")
    public boolean commit(@RequestBody String txnId) {
        return service.commit(txnId);
    }

    @PostMapping("/rollback")
    public boolean rollback(@RequestBody String txnId) {
        return service.rollback(txnId);
    }

    @RestController
    @RequestMapping("/scalar/mysql")
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE)
    public static class Mysql extends ScalarController {
        public Mysql(ScalarService.Mysql service) {
            super(service);
        }
    }

    @RestController
    @RequestMapping("/scalar/pg")
    @cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
    public static class Pg extends ScalarController {
        public Pg(ScalarService.Pg service) {
            super(service);
        }
    }

}
