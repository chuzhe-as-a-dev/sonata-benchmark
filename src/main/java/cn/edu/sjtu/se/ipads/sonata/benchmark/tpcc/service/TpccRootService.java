package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.RootService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.TpccBranchService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import cn.edu.sjtu.se.ipads.sonata.util.Routines;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

@Service
@Slf4j
public class TpccRootService extends RootService {
    private final AtomicLong counter = new AtomicLong(0);

    public void init(int warehouses, boolean clearHistories) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));
        params.add("clearHistories", String.valueOf(clearHistories));

        Map<RestClient, String> targets = Map.of(mysqlRestClient, "/tpcc/mysql/init", mysqlRestClient,
                "/tpcc/epoxy/mysql/init", pgRestClient, "/tpcc/pg/init", pgRestClient, "/tpcc/epoxy/pg/init");

        parallelPost(params, targets, "loading TPC-C databases");
    }

    public void restore(int warehouses) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));

        Map<RestClient, String> targets = Map.of(mysqlRestClient, "/tpcc/mysql/restore", mysqlRestClient,
                "/tpcc/epoxy/mysql/restore", pgRestClient, "/tpcc/pg/restore", pgRestClient, "/tpcc/epoxy/pg/restore");

        parallelPost(params, targets, "restoring TPC-C databases");
    }

    public void dump(int warehouses) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));

        Map<RestClient, String> targets = Map.of(mysqlRestClient, "/tpcc/mysql/dump", mysqlRestClient,
                "/tpcc/epoxy/mysql/dump", pgRestClient, "/tpcc/pg/dump", pgRestClient, "/tpcc/epoxy/pg/dump");

        parallelPost(params, targets, "dumping TPC-C databases");
    }

    public void dropTables(int warehouses) {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));

        mysqlRestClient.post().uri("/tpcc/mysql/drop-tables").body(params).retrieve().toBodilessEntity();
        mysqlRestClient.post().uri("/tpcc/epoxy/mysql/drop-tables").body(params).retrieve().toBodilessEntity();
        pgRestClient.post().uri("/tpcc/pg/drop-tables").body(params).retrieve().toBodilessEntity();
        pgRestClient.post().uri("/tpcc/epoxy/pg/drop-tables").body(params).retrieve().toBodilessEntity();
    }

    public void resetAndDump(int warehouses) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));

        Map<RestClient, String> targets = Map.of(mysqlRestClient, "/tpcc/mysql/reset-and-dump", mysqlRestClient,
                "/tpcc/epoxy/mysql/reset-and-dump", pgRestClient, "/tpcc/pg/reset-and-dump", pgRestClient,
                "/tpcc/epoxy/pg/reset-and-dump");

        parallelPost(params, targets, "resetting and dumping TPC-C databases");
    }

    @GlobalTransactional(timeoutMills = 10000)
    public void doWorkGlobalTxn(Setup setup, Transaction.TxnType type, boolean callTicket) {
        boolean ok = doWork(setup, type, true, callTicket);
        if (!ok) {
            // In declarative transaction management, we use exceptions to abort transaction.
            throw new GlobalTransactionRollbackException();
        }
    }

    public boolean doWork(Setup setup, Transaction.TxnType type, boolean localTxn, boolean callTicket) {
        int warehouseId = setup.worker().warehouseId();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.getPartitionId(warehouseId,
                numPartitions);

        boolean callPg = cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.atPg(partitionId, numPartitions,
                pgPercentage);
        String url;

        switch (type) {
            case NO -> url = callPg ? "/tpcc/pg/new-order" : "/tpcc/mysql/new-order";
            case PAY -> url = callPg ? "/tpcc/pg/payment" : "/tpcc/mysql/payment";
            case OS -> url = callPg ? "/tpcc/pg/order-status" : "/tpcc/mysql/order-status";
            case DEL -> url = callPg ? "/tpcc/pg/delivery" : "/tpcc/mysql/delivery";
            case SL -> url = callPg ? "/tpcc/pg/stock-level" : "/tpcc/mysql/stock-level";
            default -> throw new IllegalStateException("Unexpected value: " + type);
        }

        if (callTicket) {
            url += "-ticket";  // ticket implies local transaction, so we don't need another suffix.
        } else if (localTxn) {
            url += "-txn";
        }

        return call(setup, callPg, callTicket, url);
    }

    private boolean call(Setup setup, boolean callPg, boolean callTicket, String url) {
        RestClient client = callPg ? pgRestClient : mysqlRestClient;
        Boolean ok;
        if (callTicket) {
            long ts = counter.incrementAndGet();
            ok = client.post()
                    .uri(url)
                    .body(new TpccBranchService.WithTicket<>(ts, setup))
                    .retrieve()
                    .body(Boolean.class);
        } else {
            ok = client.post().uri(url).body(setup).retrieve().body(Boolean.class);
        }
        Objects.requireNonNull(ok, "TPC-C %s call response body unavailable".formatted(url));

        return ok;
    }

    private void parallelPost(MultiValueMap<String, String> params, Map<RestClient, String> targets,
            String taskName) throws Exception {
        Routines.timeIt(() -> {
            List<Thread> threads = new ArrayList<>();
            for (Map.Entry<RestClient, String> entry : targets.entrySet()) {
                RestClient restClient = entry.getKey();
                String url = entry.getValue();
                threads.add(new Thread(() -> restClient.post().uri(url).body(params).retrieve().toBodilessEntity()));
            }

            threads.forEach(Thread::start);
            for (Thread thread : threads) {
                thread.join();
            }
            return null;
        }, taskName, getClass());
    }

}
