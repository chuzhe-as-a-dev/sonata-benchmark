package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.spring.annotation.GlobalTransactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    public MicroWorkService(RestClient.Builder builder,
                            SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                            MicroProperties microProperties) {
        this.mysqlRestClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + microProperties.getMysqlServiceHost() + ":8080")
                .build();
        this.pgRestClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + microProperties.getPgServiceHost() + ":8080")
                .build();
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
                MultiValueMap<String, List<Integer>> params = new LinkedMultiValueMap<>();
                params.add("readSet", readSet);
                params.add("writeSet", writeSet);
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
