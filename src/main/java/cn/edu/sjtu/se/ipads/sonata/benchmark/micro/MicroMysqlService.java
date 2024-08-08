package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.spring.annotation.GlobalTransactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import javax.sql.DataSource;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class MicroMysqlService {
    private final Logger logger = LoggerFactory.getLogger(MicroMysqlService.class);
    private final JdbcClient jdbcClient;
    private final RestClient restClient;


    public MicroMysqlService(@Qualifier("mysqlDataSource") DataSource mysqlDataSource,
                             RestClient.Builder builder,
                             SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                             MicroProperties microProperties) {
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
        this.restClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + microProperties.getMysqlServiceHost() + ":8080")
                .build();
    }

    public void init(int tableSize) {
        jdbcClient.sql("drop table if exists micro").update();
        jdbcClient.sql("""
                create table micro (
                  `key`   int not null primary key,
                  `value` int not null )""").update();

        for (int rowId = 0; rowId < tableSize; rowId++) {
            jdbcClient.sql("insert into micro (`key`, value) values (:key, :value)")
                    .param("key", rowId)
                    .param("value", 0)
                    .update();
        }
    }

    @GlobalTransactional(timeoutMills = 1000)
    public void doWorkTxn(int branches, int readsPerBranch, int writesPerBranch, int tableSize) {
        boolean ok = doWork(branches, readsPerBranch, writesPerBranch, tableSize);
        if (!ok) {
            // In declarative transaction management, we use exceptions to abort transaction.
            throw new GlobalTransactionAbort();
        }
    }

    public boolean doWork(int branches, int readsPerBranch, int writesPerBranch, int tableSize) {
        for (int i = 0; i < branches; i++) {
            try {
                MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
                params.add("readsPerBranch", readsPerBranch);
                params.add("writesPerBranch", writesPerBranch);
                params.add("tableSize", tableSize);
                boolean ok = Boolean.TRUE.equals(restClient.post()
                        .uri("/micro/branch/mysql")
                        .body(params)
                        .retrieve()
                        .body(Boolean.class));
                if (!ok) {
                    logger.info("{}-th MySQL branch request aborted", i);
                    return false;
                }
            } catch (RestClientResponseException e) {
                logger.error("{}-th MySQL branch request failed in an unknown manner", i);
                throw e;
            }
        }

        return true;
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void doBranch(int readNum, int writeNum, int tableSize) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        // Do read first
        for (int i = 0; i < readNum; i++) {
            int key = random.nextInt(tableSize);
            jdbcClient.sql("select value from micro where `key`=:key")
                    .param("key", key)
                    .query(Integer.class)
                    .single();
        }

        // Do write then
        for (int i = 0; i < writeNum; i++) {
            int key = random.nextInt(tableSize);
            jdbcClient.sql("update micro set value=value+1 where `key`=:key")
                    .param("key", key)
                    .update();
        }
    }
}
