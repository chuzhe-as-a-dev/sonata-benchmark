package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.exception.BranchFailureException;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@Service
@Slf4j
public class MicroRootService extends OutboundService {
    public record BranchRequest(int tableId, List<Integer> readSet, List<Integer> writeSet) {
    }

    public void init(int tables, int tableSize) {
        long loadStart = System.currentTimeMillis();

        MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
        params.add("tableSize", tableSize);
        params.add("tables", tables);
        mysqlRestClient.post().uri("/micro/mysql/init").body(params).retrieve().toBodilessEntity();
        mysqlRestClient.post().uri("/micro/epoxy/mysql/init").body(params).retrieve().toBodilessEntity();
        pgRestClient.post().uri("/micro/pg/init").body(params).retrieve().toBodilessEntity();
        pgRestClient.post().uri("/micro/epoxy/pg/init").body(params).retrieve().toBodilessEntity();

        log.info("Done loading micro benchmark database in {}ms", System.currentTimeMillis() - loadStart);
    }

    public void doWork(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, int tableSize,
            boolean localTxn) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        Set<Integer> usedKeys = new HashSet<>();

        for (int i = 0; i < branches; i++) {
            var readSet = makeWorkingSet(readsPerBranch, tableSize, usedKeys);
            var writeSet = makeWorkingSet(writesPerBranch, tableSize, usedKeys);

            boolean callPg = random.nextInt(100) < pgPercentage;
            String url = callPg ? "/micro/pg/branch" : "/micro/mysql/branch";
            if (localTxn) {
                url += "-txn";
            }

            RestClient client = callPg ? pgRestClient : mysqlRestClient;

            BranchRequest params = new BranchRequest(i, readSet, writeSet);
            Boolean ok = client.post().uri(url).body(params).retrieve().body(Boolean.class);
            Objects.requireNonNull(ok, "Micro benchmark %d-th branch response body unavailable".formatted(i));
            if (!ok) {
                throw new BranchFailureException("%d-th branch failed".formatted(i));
            }
        }
    }

    @GlobalTransactional(timeoutMills = 10000)
    public void doWorkGlobalTxn(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch,
            int tableSize) {
        doWork(pgPercentage, branches, readsPerBranch, writesPerBranch, tableSize, true);
    }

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
}
