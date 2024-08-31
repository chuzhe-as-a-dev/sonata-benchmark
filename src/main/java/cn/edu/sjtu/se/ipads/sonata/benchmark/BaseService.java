package cn.edu.sjtu.se.ipads.sonata.benchmark;

import cn.edu.sjtu.se.ipads.sonata.utils.TimedRunner;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.web.client.RestClient;

public class BaseService extends TimedRunner {
    protected final Logger logger = LoggerFactory.getLogger(getClass());

    protected final RestClient mysqlRestClient;
    protected final RestClient pgRestClient;

    public BaseService(RestClient.Builder builder, SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                       BenchmarkProperties benchmarkProperties, ServerProperties serverProperties) {
        this.mysqlRestClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + benchmarkProperties.getMysqlServiceHost() + ":" + serverProperties.getPort())
                .build();
        this.pgRestClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + benchmarkProperties.getPgServiceHost() + ":" + serverProperties.getPort())
                .build();
    }
}
