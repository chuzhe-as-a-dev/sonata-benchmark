package cn.edu.sjtu.se.ipads.sonata.benchmark.helper;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("helper")
public class HelperController {
    private final HelperMysqlService mysqlService;
    private final HelperPgService pgService;


    public HelperController(HelperMysqlService mysqlService, HelperPgService pgService) {
        this.mysqlService = mysqlService;
        this.pgService = pgService;
    }

    @PostMapping("/populate-dummy-table/mysql")
    public void populateMysqlDummyTable() {
        mysqlService.populateDummyTable();
    }

    @PostMapping("/populate-dummy-table/pg")
    public void populatePgDummyTable() {
        pgService.populateDummyTable();
    }

    @PostMapping("/reset-tickets/mysql")
    public void resetMysqlTickets() {
        mysqlService.resetTickets();
    }

    @PostMapping("/reset-tickets/pg")
    public void resetPgTickets() {
        pgService.resetTickets();
    }

}
