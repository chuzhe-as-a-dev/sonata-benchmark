package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.controller;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.MicroWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroOrchestrationService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.MicroServiceBase;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.base.Outcomes.conclude;

abstract class MicroEntryControllerBase {
    private final MicroOrchestrationService orchestrationService;
    // The service of this entry, which runs the first branch
    private final MicroServiceBase localService;

    public MicroEntryControllerBase(MicroOrchestrationService orchestrationService, MicroServiceBase localService) {
        this.orchestrationService = orchestrationService;
        this.localService = localService;
    }

    protected AttemptOutcome workUnit(Mode mode, MicroWorkRequest request) {
        return conclude(() -> {
            if (mode == Mode.GLOBAL_TXN) {
                orchestrationService.orchestrateGlobalWork(request, localService);
            } else {
                orchestrationService.orchestrateWork(request, mode, localService);
            }
        });
    }

    protected AttemptOutcome ticketWorkUnit(WithTicket<MicroWorkRequest> request) {
        return conclude(() -> orchestrationService.orchestrateTicketWork(request, localService));
    }

    protected static Mode parseMode(String mode) {
        return switch (mode) {
            case "no-txn" -> Mode.NO_TXN;
            case "local-txn" -> Mode.LOCAL_TXN;
            case "global-txn" -> Mode.GLOBAL_TXN;
            default -> throw new IllegalArgumentException("Unexpected Micro mode: " + mode);
        };
    }

}
