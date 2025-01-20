package cn.edu.sjtu.se.ipads.sonata.baselines.scalar.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.service.ScalarMysqlService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/scalar/mysql")
public class ScalarMysqlController {

    private final ScalarMysqlService service;

    public ScalarMysqlController(ScalarMysqlService service) {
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

}
