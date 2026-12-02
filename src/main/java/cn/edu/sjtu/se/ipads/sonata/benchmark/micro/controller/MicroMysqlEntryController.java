package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.MicroWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroMysqlService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroOrchestrationService;
import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/micro")
@ConditionalOnSonataRole(SonataRole.MYSQL_SERVICE)
public class MicroMysqlEntryController extends MicroEntryControllerBase {
    public MicroMysqlEntryController(MicroOrchestrationService orchestrationService, MicroMysqlService service) {
        super(orchestrationService, service);
    }

    @PostMapping("/{mode:no-txn|local-txn|global-txn}/mysql/entries")
    public AttemptOutcome work(@PathVariable String mode, @RequestBody MicroWorkRequest request) {
        return workUnit(parseMode(mode), request);
    }

    @PostMapping("/ticket/mysql/entries")
    public AttemptOutcome ticketWork(@RequestBody WithTicket<MicroWorkRequest> request) {
        return ticketWorkUnit(request);
    }

}
