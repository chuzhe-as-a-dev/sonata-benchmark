package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.RootService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Transaction;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import cn.edu.sjtu.se.ipads.sonata.util.TimedRunner;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.concurrent.atomic.AtomicLong;

@Service
@Slf4j
public class TpccRootService extends RootService {
    private final AtomicLong counter = new AtomicLong(0);

    public void init(int warehouses, boolean clearHistories) {
        TimedRunner.runAndTime(() -> {
            MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
            params.add("warehouses", String.valueOf(warehouses));
            params.add("clearHistories", String.valueOf(clearHistories));

            mysqlRestClient.post().uri("/tpcc/mysql/init").body(params).retrieve().toBodilessEntity();
            mysqlRestClient.post().uri("/tpcc/mysql/epoxy/init").body(params).retrieve().toBodilessEntity();
            pgRestClient.post().uri("/tpcc/pg/init").body(params).retrieve().toBodilessEntity();
            pgRestClient.post().uri("/tpcc/pg/epoxy/init").body(params).retrieve().toBodilessEntity();
        }, "loading TPC-C databases", getClass());
    }

    @GlobalTransactional(timeoutMills = 10000)
    public void doWorkTxn(Distribution distribution, Transaction.TxnType type, boolean callTicket) {
        boolean ok = doWork(distribution, type, callTicket);
        if (!ok) {
            // In declarative transaction management, we use exceptions to abort transaction.
            throw new GlobalTransactionAbort();
        }
    }

    public boolean doWork(Distribution dist, Transaction.TxnType type, boolean callTicket) {
        boolean pgHomeWarehouse = Routines.atPg(dist.warehouseId(), dist.numWarehouses(), dist.pgPercentage());

        switch (type) {
            case NO -> {
                return doNewOrder(dist, pgHomeWarehouse, callTicket);
            }
            case PAY -> {
                return doPayment(dist, pgHomeWarehouse, callTicket);
            }
            case OS -> {
                return doOrderStatus(dist, pgHomeWarehouse);
            }
            case DEL -> {
                return doDelivery(dist, pgHomeWarehouse);
            }
            case SL -> {
                return doStockLevel(dist, pgHomeWarehouse);
            }
        }

        throw new RuntimeException("Wrong txn type");
    }

    public boolean doNewOrder(Distribution distribution, boolean callPg, boolean callTicket) {
        String url = callPg ? "/tpcc/pg/new-order" : "/tpcc/mysql/new-order";
        if (callTicket) {
            url += "-ticket";
        }
        RestClient client = callPg ? pgRestClient : mysqlRestClient;

        boolean ok;
        try {
            ok = call(distribution, callTicket, url, client);
        } catch (RestClientResponseException e) {
            log.error("New order transaction at a {} warehouse failed in an unknown manner",
                    callPg ? "PostgreSQL" : "MySQL");
            throw e;
        }

        return ok;
    }

    public boolean doPayment(Distribution distribution, boolean callPg, boolean callTicket) {
        String url = callPg ? "/tpcc/pg/payment" : "/tpcc/mysql/payment";
        if (callTicket) {
            url += "-ticket";
        }
        RestClient client = callPg ? pgRestClient : mysqlRestClient;

        boolean ok;
        try {
            ok = call(distribution, callTicket, url, client);
        } catch (RestClientResponseException e) {
            log.error("Payment transaction at a {} warehouse failed in an unknown manner",
                    callPg ? "PostgreSQL" : "MySQL");
            throw e;
        }

        return ok;
    }

    private boolean call(Distribution distribution, boolean callTicket, String url, RestClient client) {
        boolean ok;
        if (callTicket) {
            long ts = counter.incrementAndGet();
            ok = Boolean.TRUE.equals(client.post()
                    .uri(url)
                    .body(new TpccBranchService.WithTicket<>(ts, distribution))
                    .retrieve()
                    .body(Boolean.class));
        } else {
            ok = Boolean.TRUE.equals(client.post().uri(url).body(distribution).retrieve().body(Boolean.class));
        }
        return ok;
    }

    public boolean doOrderStatus(Distribution distribution, boolean callPg) {
        String url = callPg ? "/tpcc/pg/order-status" : "/tpcc/mysql/order-status";
        RestClient client = callPg ? pgRestClient : mysqlRestClient;

        boolean ok;
        try {
            ok = Boolean.TRUE.equals(client.post().uri(url).body(distribution).retrieve().body(Boolean.class));
        } catch (RestClientResponseException e) {
            log.error("Order status transaction at a {} warehouse failed in an unknown manner",
                    callPg ? "PostgreSQL" : "MySQL");
            throw e;
        }

        return ok;
    }

    public boolean doDelivery(Distribution distribution, boolean callPg) {
        String url = callPg ? "/tpcc/pg/delivery" : "/tpcc/mysql/delivery";
        RestClient client = callPg ? pgRestClient : mysqlRestClient;

        boolean ok;
        try {
            ok = Boolean.TRUE.equals(client.post().uri(url).body(distribution).retrieve().body(Boolean.class));
        } catch (RestClientResponseException e) {
            log.error("Delivery transaction at a {} warehouse failed in an unknown manner",
                    callPg ? "PostgreSQL" : "MySQL");
            throw e;
        }

        return ok;
    }

    public boolean doStockLevel(Distribution distribution, boolean callPg) {
        String url = callPg ? "/tpcc/pg/stock-level" : "/tpcc/mysql/stock-level";
        RestClient client = callPg ? pgRestClient : mysqlRestClient;

        boolean ok;
        try {
            ok = Boolean.TRUE.equals(client.post().uri(url).body(distribution).retrieve().body(Boolean.class));
        } catch (RestClientResponseException e) {
            log.error("Stock level transaction at a {} warehouse failed in an unknown manner",
                    callPg ? "PostgreSQL" : "MySQL");
            throw e;
        }

        return ok;
    }
}
