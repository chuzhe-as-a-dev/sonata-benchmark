package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.BenchmarkService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.BranchRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.MicroWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

@Service
@ConditionalOnSonataRole(SonataRole.LOAD_GENERATOR)
@Slf4j
public class MicroWorkloadService extends BenchmarkService<MicroWorkloadService.Work> {

    private final AtomicLong ticketCounter = new AtomicLong();
    private int tableSize;
    private int branchesPerTxn;
    private int readsPerBranch;
    private int writesPerBranch;
    private double skewness;

    public void init(Duration warmUp, Duration measure, Duration interval, int pgPercentage, Mode mode,
            int tableSize, int branchesPerTxn, int readsPerBranch, int writesPerBranch, double skewness) {
        init(warmUp, measure, interval, pgPercentage, mode);

        if (skewness < 0.5 || skewness >= 1.0) {
            throw new IllegalArgumentException(
                    "skewness must be between 0.5 (inclusive) and 1.0 (exclusive) but was " + skewness);
        }

        if ((int) ((1 - skewness) * tableSize) == 0) {
            throw new IllegalArgumentException("skewed access range, (1-skewness)*tableSize, must be greater than 0");
        }

        if ((readsPerBranch + writesPerBranch) * branchesPerTxn * skewness > (int) ((1 - skewness) * tableSize)) {
            throw new IllegalArgumentException(
                    "(reads + writes) * branches * skewness > (1-skewness) * table size, intra-txn conflicts will occur");
        }


        this.tableSize = tableSize;
        this.branchesPerTxn = branchesPerTxn;
        this.readsPerBranch = readsPerBranch;
        this.writesPerBranch = writesPerBranch;
        this.skewness = skewness;
    }

    @Override
    protected Work makeWork(int workerId) {
        MicroWorkRequest request = makeWorkRequest();
        // The entry is at the first branch's service, except for Epoxy, whose coordinator is at PG
        boolean orchestratorAtPg = mode == Mode.EPOXY || request.branches().getFirst().pg();
        return new Work(request, orchestratorAtPg);
    }

    @Override
    protected List<Integer> ticketPartitions(boolean pg) {
        // Every table ID may be routed to either database, independently for each transaction.
        return IntStream.range(0, branchesPerTxn).boxed().toList();
    }

    private MicroWorkRequest makeWorkRequest() {
        Set<Integer> usedKeys = new HashSet<>();
        List<MicroWorkRequest.TargetedBranch> branches = new ArrayList<>();
        for (int i = 0; i < branchesPerTxn; i++) {
            List<Integer> readSet = makeWorkingSet(readsPerBranch, tableSize, usedKeys, skewness);
            List<Integer> writeSet = makeWorkingSet(writesPerBranch, tableSize, usedKeys, skewness);
            boolean atPg = ThreadLocalRandom.current().nextInt(100) < pgPercentage;
            branches.add(new MicroWorkRequest.TargetedBranch(atPg, new BranchRequest(i, readSet, writeSet)));
        }
        return new MicroWorkRequest(branches);
    }

    @Override
    protected AttemptOutcome attempt(Work work) {
        MicroWorkRequest request = work.request();
        RestClient client = work.orchestratorAtPg() ? pgRestClient : mysqlRestClient;
        String database = work.orchestratorAtPg() ? "pg" : "mysql";
        String url = switch (mode) {
            case EPOXY -> "/micro/epoxy/pg/entries";
            case SCALAR -> "/micro/scalar/%s/entries".formatted(database);
            case TICKET -> "/micro/ticket/%s/entries".formatted(database);
            case NO_TXN -> "/micro/no-txn/%s/entries".formatted(database);
            case LOCAL_TXN -> "/micro/local-txn/%s/entries".formatted(database);
            case GLOBAL_TXN -> "/micro/global-txn/%s/entries".formatted(database);
        };
        Object body = mode == Mode.TICKET
                ? new WithTicket<>(ticketCounter.incrementAndGet(), request)
                : request;
        return attemptWorkflow(client, url, body);
    }

    record Work(MicroWorkRequest request, boolean orchestratorAtPg) {
    }

    public static List<Integer> makeWorkingSet(int opsPerBranch, int tableSize, Set<Integer> usedKeys,
            double skewness) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<Integer> workingSet = new ArrayList<>();
        while (workingSet.size() < opsPerBranch * skewness) {
            int candidate = random.nextInt(0, (int) (tableSize * (1 - skewness)));
            if (usedKeys.add(candidate)) {
                workingSet.add(candidate);
            }
        }
        while (workingSet.size() < opsPerBranch) {
            int candidate = random.nextInt((int) (tableSize * (1 - skewness)), tableSize);
            if (usedKeys.add(candidate)) {
                workingSet.add(candidate);
            }
        }
        return workingSet;
    }

    @Override
    protected String runInfo() {
        return "SZ=%d, PG=%d, BR=%d, R=%d, W=%d, SKEW=%.02f".formatted(tableSize, pgPercentage, branchesPerTxn,
                readsPerBranch, writesPerBranch, skewness);
    }

    @Override
    protected void postRun() {
        super.postRun();
        if (mode == Mode.EPOXY) {
            mysqlRestClient.post().uri("/micro/epoxy/mysql/control/audit").retrieve().toBodilessEntity();
            pgRestClient.post().uri("/micro/epoxy/pg/control/audit").retrieve().toBodilessEntity();
        }
    }
}
