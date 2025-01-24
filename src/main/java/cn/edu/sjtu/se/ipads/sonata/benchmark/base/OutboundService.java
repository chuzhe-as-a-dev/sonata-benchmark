package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
public class OutboundService {
    protected RestClient mysqlRestClient;
    protected RestClient pgRestClient;
    protected RestClient aggregateClient;

    @Autowired
    public final void setMysqlRestClient(RestClient.Builder builder,
            SeataRestTemplateInterceptor seataRestTemplateInterceptor, BenchmarkProperties benchmarkProperties,
            ServerProperties serverProperties) {
        this.mysqlRestClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + benchmarkProperties.getMysqlServiceHost() + ":" + serverProperties.getPort())
                .build();
    }

    @Autowired
    public final void setPgRestClient(RestClient.Builder builder,
            SeataRestTemplateInterceptor seataRestTemplateInterceptor, BenchmarkProperties benchmarkProperties,
            ServerProperties serverProperties) {
        this.pgRestClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + benchmarkProperties.getPgServiceHost() + ":" + serverProperties.getPort())
                .build();
    }

    @Autowired
    public final void setAggregateClient(RestClient.Builder builder,
            SeataRestTemplateInterceptor seataRestTemplateInterceptor, BenchmarkProperties benchmarkProperties,
            ServerProperties serverProperties) {
        this.aggregateClient = builder.clone()
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://" + benchmarkProperties.getAggregateServiceHost() + ":" + serverProperties.getPort())
                .build();
    }

    protected void parallelPost(MultiValueMap<String, String> params, List<Map.Entry<RestClient, String>> targets,
            String taskName) throws Exception {
        Routines.timeIt(() -> {
            AtomicBoolean error = new AtomicBoolean(false);

            List<Thread> threads = new ArrayList<>();
            for (Map.Entry<RestClient, String> entry : targets) {
                RestClient restClient = entry.getKey();
                String url = entry.getValue();
                var thread = new Thread(() -> restClient.post().uri(url).body(params).retrieve().toBodilessEntity());
                thread.setUncaughtExceptionHandler((t, e) -> {
                    log.error(e.getMessage(), e);
                    error.set(true);
                });

                threads.add(thread);
            }

            threads.forEach(Thread::start);
            for (Thread thread : threads) {
                thread.join();
            }

            if (error.get()) {
                throw new RuntimeException("parallelPost failed");
            }
            return null;
        }, taskName, getClass());
    }
}
