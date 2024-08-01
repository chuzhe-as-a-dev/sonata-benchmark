package cn.edu.sjtu.se.ipads.sonata.benchmark.micro;

import cn.edu.sjtu.se.ipads.sonata.exception.GracefulTransactionFailure;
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

    @GlobalTransactional(timeoutMills = 1000, rollbackFor = {GracefulTransactionFailure.class})
    public void doRwTxn(int readReqs, int readsPerReq, int writeReqs, int writesPerReq, int tableSize) {
        boolean ok = doRw(readReqs, readsPerReq, writeReqs, writesPerReq, tableSize);
        if (!ok) {
            throw new GracefulTransactionFailure("Global transaction failed in a known manner, see logs.");
        }
    }

    public boolean doRw(int readReqs, int readsPerReq, int writeReqs, int writesPerReq, int tableSize) {
        for (int i = 0; i < readReqs; i++) {
            try {
                boolean ok = Boolean.TRUE.equals(restClient.get()
                        .uri("/micro/mysql/do-read?readNum={rn}&tableSize={ts}", readsPerReq, tableSize)
                        .retrieve()
                        .body(Boolean.class));
                if (!ok) {
                    return false;
                }
            } catch (RestClientResponseException e) {
                logger.error("{}-th MySQL do-read request failed", i);
                throw e;
            }
        }

        for (int i = 0; i < writeReqs; i++) {
            try {
                MultiValueMap<String, Integer> params = new LinkedMultiValueMap<>();
                params.add("writeNum", writesPerReq);
                params.add("tableSize", tableSize);
                boolean ok = Boolean.TRUE.equals(restClient.post()
                        .uri("/micro/mysql/do-write")
                        .body(params)
                        .retrieve()
                        .body(Boolean.class));
                if (!ok) {
                    return false;
                }
            } catch (RestClientResponseException e) {
                logger.error("{}-th MySQL do-write request failed", i);
                throw e;
            }
        }

        return true;
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void doRead(int readNum, int tableSize) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < readNum; i++) {
            int key = random.nextInt(tableSize);
            jdbcClient.sql("select value from micro where `key`=:key")
                    .param("key", key)
                    .query(Integer.class)
                    .single();
        }
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void doWrite(int writeNum, int tableSize) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < writeNum; i++) {
            int key = random.nextInt(tableSize);
            jdbcClient.sql("update micro set value=value+1 where `key`=:key")
                    .param("key", key)
                    .update();
        }
    }
}
