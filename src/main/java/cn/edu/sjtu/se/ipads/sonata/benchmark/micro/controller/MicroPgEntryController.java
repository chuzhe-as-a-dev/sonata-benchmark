package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.MicroWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroPgService;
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
@ConditionalOnSonataRole(SonataRole.PG_SERVICE)
public class MicroPgEntryController extends MicroEntryControllerBase {
    public MicroPgEntryController(MicroOrchestrationService orchestrationService, MicroPgService service) {
        super(orchestrationService, service);
    }

    @PostMapping("/{mode:no-txn|local-txn|global-txn}/pg/entries")
    public AttemptOutcome work(@PathVariable String mode, @RequestBody MicroWorkRequest request) {
        return workUnit(parseMode(mode), request);
    }

    @PostMapping("/ticket/pg/entries")
    public AttemptOutcome ticketWork(@RequestBody WithTicket<MicroWorkRequest> request) {
        return ticketWorkUnit(request);
    }

}
