package cn.edu.sjtu.se.ipads.sonata;

import cn.edu.sjtu.se.ipads.sonata.role.SonataRole;
import cn.edu.sjtu.se.ipads.sonata.role.MembershipProperties;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import org.apache.hc.client5.http.classic.HttpClient;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE;
import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

// The HTTP clients to the database services, which every process reaches at its own port
@Component
public class Peers {
    private final Map<SonataRole, RestClient> timedClients = new EnumMap<>(SonataRole.class);
    private final Map<SonataRole, RestClient> untimedClients = new EnumMap<>(SonataRole.class);

    public Peers(RestClient.Builder builder, HttpClient httpClient, SeataRestTemplateInterceptor xidHeader, MembershipProperties membership, ServerProperties server, Timeouts timeouts) {
        // A request within a global transaction gives up on a peer silent for longer than the transaction lives
        var timedRequests = new HttpComponentsClientHttpRequestFactory(httpClient);
        timedRequests.setReadTimeout(timeouts.untilGlobalDecided());
        var untimedRequests = new HttpComponentsClientHttpRequestFactory(httpClient);
        for (SonataRole service : List.of(MYSQL_SERVICE, PG_SERVICE)) {
            RestClient.Builder peer = builder.clone()
                    .requestInterceptor(xidHeader)
                    .baseUrl("http://" + membership.of(service).host() + ":" + server.getPort());
            timedClients.put(service, peer.clone().requestFactory(timedRequests).build());
            untimedClients.put(service, peer.clone().requestFactory(untimedRequests).build());
        }
    }

    // For requests within global transactions, which the XID header joins them to
    public RestClient withTimeout(SonataRole service) {
        return timedClients.get(service);
    }

    // For requests outside global transactions, such as control operations
    public RestClient withoutTimeout(SonataRole service) {
        return untimedClients.get(service);
    }
}
