package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.BranchRequest;
import cn.edu.sjtu.se.ipads.sonata.exception.BranchFailureException;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

@Service
@Slf4j
public class MicroRootService extends OutboundService {

    private final AtomicLong counter = new AtomicLong(0);

    public static List<Integer> makeWorkingSet(int opsPerBranch, int tableSize, Set<Integer> usedKeys) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<Integer> workingSet = new ArrayList<>();
        while (workingSet.size() < opsPerBranch) {
            int candidate = random.nextInt(tableSize);
            if (!usedKeys.contains(candidate)) {
                usedKeys.add(candidate);
                workingSet.add(candidate);
            }
        }
        return workingSet;
    }

    public void init(int tables, int tableSize, boolean drop, Mode mode) {
        long loadStart = System.currentTimeMillis();

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("tableSize", String.valueOf(tableSize));
        params.add("tables", String.valueOf(tables));
        params.add("drop", String.valueOf(drop));

        String mysqlUri, pgUri;
        if (mode == Mode.EPOXY) {
            mysqlUri = "/micro/epoxy/mysql/init";
            pgUri = "/micro/epoxy/pg/init";
        } else if (mode == Mode.SCALAR) {
            mysqlUri = "/micro/scalar/mysql/init";
            pgUri = "/micro/scalar/pg/init";
        } else {
            mysqlUri = "/micro/mysql/init";
            pgUri = "/micro/pg/init";
        }
        mysqlRestClient.post().uri(mysqlUri).body(params).retrieve().toBodilessEntity();
        pgRestClient.post().uri(pgUri).body(params).retrieve().toBodilessEntity();

        log.info("Done loading micro benchmark database in {}ms", System.currentTimeMillis() - loadStart);
    }

    public void doWork(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, int tableSize,
            Mode mode) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        long ts = 0;
        if (mode == Mode.TICKET) {
            ts = counter.incrementAndGet();
        }

        Set<Integer> usedKeys = new HashSet<>();

        for (int i = 0; i < branches; i++) {
            var readSet = makeWorkingSet(readsPerBranch, tableSize, usedKeys);
            var writeSet = makeWorkingSet(writesPerBranch, tableSize, usedKeys);

            boolean callPg = random.nextInt(100) < pgPercentage;
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            String url = callPg ? "/micro/pg/branch" : "/micro/mysql/branch";

            Boolean ok;
            if (mode == Mode.TICKET) {
                url += "-ticket";
                var params = new WithTicket<>(ts, new BranchRequest(i, readSet, writeSet));
                ok = client.post().uri(url).body(params).retrieve().body(Boolean.class);
            } else {
                if (mode == Mode.LOCAL_TXN || mode == Mode.GLOBAL_TXN) {
                    url += "-txn";
                }

                BranchRequest params = new BranchRequest(i, readSet, writeSet);
                ok = client.post().uri(url).body(params).retrieve().body(Boolean.class);
            }

            Objects.requireNonNull(ok, "Micro benchmark %d-th branch response body unavailable".formatted(i));
            if (!ok) {
                throw new BranchFailureException("%d-th branch failed".formatted(i));
            }
        }
    }

    @GlobalTransactional(timeoutMills = 10000)
    public void doWorkGlobalTxn(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, int tableSize,
            Mode mode) {
        if (Objects.requireNonNull(mode) != Mode.GLOBAL_TXN && mode != Mode.TICKET) {
            throw new IllegalStateException("Unexpected value: " + mode);
        }

        doWork(pgPercentage, branches, readsPerBranch, writesPerBranch, tableSize, mode);
    }

}
