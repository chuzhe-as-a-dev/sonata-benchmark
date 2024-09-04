package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.services;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BaseRootService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Mix;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import io.seata.spring.annotation.GlobalTransactional;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.concurrent.ThreadLocalRandom;

@Service
public class TpccRootService extends BaseRootService {
    public void init(int warehouses, boolean clearHistories) {
        runWithTiming(() -> {
            MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
            params.add("warehouses", String.valueOf(warehouses));
            params.add("clearHistories", String.valueOf(clearHistories));

            mysqlRestClient.post().uri("/tpcc/mysql/init").body(params).retrieve().toBodilessEntity();
            pgRestClient.post().uri("/tpcc/pg/init").body(params).retrieve().toBodilessEntity();
        }, "loading TPC-C databases");
    }

    // Note that this puts Delivery of 10 districts into a big transaction. TPC-C allows breaking them into 10 smaller
    // transactions. Doing so may improve the throughput, but that not of our interest.
    // Note that this puts Stock Level under serializable isolation, but read committed is sufficient by TPC-C.
    // Note that this treats Delivery, Order Status, Stock Level as global transactions, but they are indeed local,
    // non-distributed ones.
    @GlobalTransactional
    public void doWorkTxn(Distribution distribution, Mix mix) {
        boolean ok = doWork(distribution, mix);
        if (!ok) {
            // In declarative transaction management, we use exceptions to abort transaction.
            throw new GlobalTransactionAbort();
        }
    }

    public boolean doWork(Distribution dist, Mix mix) {
        boolean pgHomeWarehouse = Routines.atPg(dist.warehouseId(), dist.numWarehouses(), dist.pgPercentage());

        int dice = ThreadLocalRandom.current().nextInt(100);
        if (dice < mix.newOrder()) {
            return doNewOrder(dist, pgHomeWarehouse);
        }
        dice -= mix.newOrder();

        if (dice < mix.payment()) {
            return doPayment(dist, pgHomeWarehouse);
        }
        dice -= mix.payment();

        if (dice < mix.orderStatus()) {
            return doOrderStatus(dist, pgHomeWarehouse);
        }
        dice -= mix.orderStatus();

        if (dice < mix.delivery()) {
            return doDelivery(dist, pgHomeWarehouse);
        }

        return doStockLevel(dist, pgHomeWarehouse);
    }

    public boolean doNewOrder(Distribution distribution, boolean callPg) {
        String url = callPg ? "/tpcc/pg/new-order" : "/tpcc/mysql/new-order";
        RestClient client = callPg ? pgRestClient : mysqlRestClient;

        boolean ok;
        try {
            ok = Boolean.TRUE.equals(client.post().uri(url).body(distribution).retrieve().body(Boolean.class));
        } catch (RestClientResponseException e) {
            logger.error("New order transaction at a {} warehouse failed in an unknown manner",
                    callPg ? "PostgreSQL" : "MySQL");
            throw e;
        }

        return ok;
    }

    public boolean doPayment(Distribution distribution, boolean callPg) {
        String url = callPg ? "/tpcc/pg/payment" : "/tpcc/mysql/payment";
        RestClient client = callPg ? pgRestClient : mysqlRestClient;

        boolean ok;
        try {
            ok = Boolean.TRUE.equals(client.post().uri(url).body(distribution).retrieve().body(Boolean.class));
        } catch (RestClientResponseException e) {
            logger.error("Payment transaction at a {} warehouse failed in an unknown manner",
                    callPg ? "PostgreSQL" : "MySQL");
            throw e;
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
            logger.error("Order status transaction at a {} warehouse failed in an unknown manner",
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
            logger.error("Delivery transaction at a {} warehouse failed in an unknown manner",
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
            logger.error("Stock level transaction at a {} warehouse failed in an unknown manner",
                    callPg ? "PostgreSQL" : "MySQL");
            throw e;
        }

        return ok;
    }
}
