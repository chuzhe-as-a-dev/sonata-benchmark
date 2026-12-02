package cn.edu.sjtu.se.ipads.sonata.benchmark.base;

import cn.edu.sjtu.se.ipads.sonata.Peers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.RestClient;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE;
import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

// Base of the services that send requests within workflows, which a global transaction's lifetime bounds
public class OutboundService {
    protected Peers peers;
    protected RestClient mysqlRestClient;
    protected RestClient pgRestClient;

    @Autowired
    public final void setPeers(Peers peers) {
        this.peers = peers;
        this.mysqlRestClient = peers.withTimeout(MYSQL_SERVICE);
        this.pgRestClient = peers.withTimeout(PG_SERVICE);
    }
}
