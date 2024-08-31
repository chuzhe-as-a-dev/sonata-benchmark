package cn.edu.sjtu.se.ipads.sonata.benchmark;

import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.web.client.RestClient;

public class BaseWorkService extends BaseService {
    public BaseWorkService(RestClient.Builder builder, SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                           BenchmarkProperties benchmarkProperties, ServerProperties serverProperties) {
        super(builder, seataRestTemplateInterceptor, benchmarkProperties, serverProperties);
    }

    public void prepareDummyTable() {
        runWithTiming(() -> {
            mysqlRestClient.post().uri("/helper/populate-dummy-table/mysql").retrieve().toBodilessEntity();
            pgRestClient.post().uri("/helper/populate-dummy-table/pg").retrieve().toBodilessEntity();
        }, "populating dummy table");
    }
}
