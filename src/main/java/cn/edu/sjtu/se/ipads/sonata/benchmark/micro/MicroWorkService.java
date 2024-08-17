package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.spring.annotation.GlobalTransactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class MicroWorkService {
    private final Logger logger = LoggerFactory.getLogger(MicroWorkService.class);

    private final RestClient mysqlRestClient;
    private final RestClient pgRestClient;

    public record BranchRequest(int tableId, List<Integer> readSet, List<Integer> writeSet) {
    }

    public MicroWorkService(RestClient.Builder builder,
                            SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                            MicroProperties microProperties,
                            ServerProperties serverProperties) {
        this.mysqlRestClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + microProperties.getMysqlServiceHost() + ":" + serverProperties.getPort())
                .build();
        this.pgRestClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + microProperties.getPgServiceHost() + ":" + serverProperties.getPort())
                .build();
    }

    public void init(int tables, int tableSize) {
        long loadStart = System.currentTimeMillis();

        MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
        params.add("tableSize", tableSize);
        params.add("tables", tables);
        mysqlRestClient.post().uri("/micro/init/mysql").body(params).retrieve().toBodilessEntity();
        pgRestClient.post().uri("/micro/init/pg").body(params).retrieve().toBodilessEntity();

        logger.info("Done loading micro benchmark database in {}ms", System.currentTimeMillis() - loadStart);
    }

    public void prepareDummyTable() {
        long loadStart = System.currentTimeMillis();

        mysqlRestClient.post().uri("/helper/populate-dummy-table/mysql").retrieve().toBodilessEntity();
        pgRestClient.post().uri("/helper/populate-dummy-table/pg").retrieve().toBodilessEntity();

        logger.info("Done populating dummy tables in {}ms", System.currentTimeMillis() - loadStart);
    }

    @GlobalTransactional(timeoutMills = 1000)
    public void doWorkTxn(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, int tableSize) {
        boolean ok = doWork(pgPercentage, branches, readsPerBranch, writesPerBranch, tableSize);
        if (!ok) {
            // In declarative transaction management, we use exceptions to abort transaction.
            throw new GlobalTransactionAbort();
        }
    }

    public boolean doWork(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, int tableSize) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        Set<Integer> usedKeys = new HashSet<>();

        for (int i = 0; i < branches; i++) {
            var readSet = makeWorkingSet(readsPerBranch, tableSize, usedKeys);
            var writeSet = makeWorkingSet(writesPerBranch, tableSize, usedKeys);

            boolean callPg = random.nextInt(100) < pgPercentage;
            String url = callPg ? "/micro/branch/pg" : "/micro/branch/mysql";
            RestClient client = callPg ? mysqlRestClient : pgRestClient;

            try {
                BranchRequest params = new BranchRequest(i, readSet, writeSet);
                boolean ok = Boolean.TRUE.equals(client.post()
                        .uri(url)
                        .body(params)
                        .retrieve()
                        .body(Boolean.class));
                if (!ok) {
                    logger.trace("{}-th branch request ({}) aborted", i, callPg ? "PostgreSQL" : "MySQL");
                    return false;
                }
            } catch (RestClientResponseException e) {
                logger.error("{}-th branch request ({}) failed in an unknown manner",
                        i,
                        callPg ? "PostgreSQL" : "MySQL");
                throw e;
            }
        }

        return true;
    }

    private List<Integer> makeWorkingSet(int writesPerBranch, int tableSize, Set<Integer> usedKeys) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<Integer> workingSet = new ArrayList<>();
        while (workingSet.size() < writesPerBranch) {
            int candidate = random.nextInt(tableSize);
            if (!usedKeys.contains(candidate)) {
                usedKeys.add(candidate);
                workingSet.add(candidate);
            }
        }
        return workingSet;
    }
}
