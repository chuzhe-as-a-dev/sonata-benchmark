package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BaseWorkService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Mix;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.spring.annotation.GlobalTransactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.concurrent.ThreadLocalRandom;

@Service
public class TpccWorkService extends BaseWorkService {
    private final Logger logger = LoggerFactory.getLogger(TpccWorkService.class);

    public static boolean atPg(int warehouseId, int numWarehouses, int pgPercentage) {
        return warehouseId <= (pgPercentage / 100.0 * numWarehouses);
    }

    public TpccWorkService(RestClient.Builder builder,
                           SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                           BenchmarkProperties benchmarkProperties,
                           ServerProperties serverProperties) {
        super(builder, seataRestTemplateInterceptor, benchmarkProperties, serverProperties);
    }

    public void init(int warehouses, boolean clearHistories) {
        long loadStart = System.currentTimeMillis();

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));
        params.add("clearHistories", String.valueOf(clearHistories));

        mysqlRestClient.post().uri("/tpcc/init/mysql").body(params).retrieve().toBodilessEntity();
        pgRestClient.post().uri("/tpcc/init/pg").body(params).retrieve().toBodilessEntity();

        logger.info("Done loading TPC-C database in {}ms", System.currentTimeMillis() - loadStart);
    }

    @GlobalTransactional(timeoutMills = 1000)
    public void doWorkTxn(Distribution distribution, Mix mix) {
        boolean ok = doWork(distribution, mix);
        if (!ok) {
            // In declarative transaction management, we use exceptions to abort transaction.
            throw new GlobalTransactionAbort();
        }
    }

    public boolean doWork(Distribution dist, Mix mix) {
        boolean pgHomeWarehouse = atPg(dist.warehouseId(), dist.numWarehouses(), dist.pgPercentage());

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
        String url = callPg ? "/tpcc/new-order/pg" : "/tpcc/new-order/mysql";
        RestClient client = callPg ? mysqlRestClient : pgRestClient;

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
        String url = callPg ? "/tpcc/payment/pg" : "/tpcc/payment/mysql";
        RestClient client = callPg ? mysqlRestClient : pgRestClient;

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
        String url = callPg ? "/tpcc/order-status/pg" : "/tpcc/order-status/mysql";
        RestClient client = callPg ? mysqlRestClient : pgRestClient;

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
        String url = callPg ? "/tpcc/delivery/pg" : "/tpcc/delivery/mysql";
        RestClient client = callPg ? mysqlRestClient : pgRestClient;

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
        String url = callPg ? "/tpcc/stock-level/pg" : "/tpcc/stock-level/mysql";
        RestClient client = callPg ? mysqlRestClient : pgRestClient;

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
