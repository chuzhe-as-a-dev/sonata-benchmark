package cn.edu.sjtu.se.ipads.sonata;

import org.apache.hc.client5.http.classic.HttpClient;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// The blocking HTTP client that the clients to the services share, whose I/O runs on the calling virtual thread
@Configuration
public class HttpClientConfig {

    @Bean
    public HttpClient httpClient(@Value("${sonata.http.max-connections}") int maxConnections) {
        var connections = PoolingHttpClientConnectionManagerBuilder.create()
                .setMaxConnPerRoute(maxConnections)
                // Each service has its own limit, so the total adds none
                .setMaxConnTotal(Integer.MAX_VALUE)
                .build();
        // A request waits for a pooled connection and for its response without limit, unless its client sets one
        var requests = RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.INFINITE)
                .setResponseTimeout(Timeout.INFINITE)
                .build();
        return HttpClients.custom()
                .setConnectionManager(connections)
                .setDefaultRequestConfig(requests)
                .build();
    }
}
