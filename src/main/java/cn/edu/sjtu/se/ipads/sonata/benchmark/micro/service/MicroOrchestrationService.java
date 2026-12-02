package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.BranchRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.MicroWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.exception.BranchFailureException;
import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.apache.seata.spring.annotation.GlobalTransactional;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Objects;

@Service
@ConditionalOnSonataRole({SonataRole.MYSQL_SERVICE, SonataRole.PG_SERVICE})
public class MicroOrchestrationService extends OutboundService {
    public void orchestrateWork(MicroWorkRequest request, Mode mode, MicroServiceBase localService) {
        if (mode != Mode.NO_TXN && mode != Mode.LOCAL_TXN) {
            throw new IllegalArgumentException("Unexpected non-global mode: " + mode);
        }
        executeBranches(request, mode, null, localService);
    }

    @GlobalTransactional
    public void orchestrateGlobalWork(MicroWorkRequest request, MicroServiceBase localService) {
        executeBranches(request, Mode.GLOBAL_TXN, null, localService);
    }

    @GlobalTransactional
    public void orchestrateTicketWork(WithTicket<MicroWorkRequest> request, MicroServiceBase localService) {
        executeBranches(request.wrapped(), Mode.TICKET, request.ticket(), localService);
    }

    // The entry is at the first branch's service, which runs that branch without a request to itself
    private void executeBranches(MicroWorkRequest request, Mode mode, Long ticket, MicroServiceBase localService) {
        List<MicroWorkRequest.TargetedBranch> branches = request.branches();
        executeLocalBranch(localService, branches.getFirst().branch(), mode, ticket);
        for (MicroWorkRequest.TargetedBranch target : branches.subList(1, branches.size())) {
            RestClient client = target.pg() ? pgRestClient : mysqlRestClient;
            String database = target.pg() ? "pg" : "mysql";
            String branchMode = switch (mode) {
                case NO_TXN -> "no-txn";
                case LOCAL_TXN -> "local-txn";
                case GLOBAL_TXN -> "global-txn";
                case TICKET -> "ticket";
                default -> throw new IllegalArgumentException("Unexpected Micro branch mode: " + mode);
            };
            String url = "/micro/%s/%s/branches".formatted(branchMode, database);
            BranchRequest branch = target.branch();
            Object body = mode == Mode.TICKET
                    ? new WithTicket<>(Objects.requireNonNull(ticket, "Ticket is required"), branch)
                    : branch;
            Boolean ok = client.post().uri(url).body(body).retrieve().body(Boolean.class);
            Objects.requireNonNull(ok,
                    "Micro benchmark %d-th branch response body unavailable".formatted(branch.tableId()));
            if (!ok) {
                throw new BranchFailureException("%d-th branch failed".formatted(branch.tableId()));
            }
        }
    }

    private void executeLocalBranch(MicroServiceBase localService, BranchRequest branch, Mode mode, Long ticket) {
        if (mode == Mode.NO_TXN) {
            localService.doBranch(branch.tableId(), branch.readSet(), branch.writeSet());
        } else {
            localService.doBranchTxn(branch.tableId(), branch.readSet(), branch.writeSet(), ticket);
        }
    }
}
