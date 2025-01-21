package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.Routines;
import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

@Service
@Slf4j
public class TpccRootService extends OutboundService {
    private final AtomicLong counter = new AtomicLong(0);

    public void init(int warehouses, boolean clearHistories, Optional<Boolean> skipItemLoad,
            Optional<Integer> concurrency, Mode mode) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));
        params.add("clearHistories", String.valueOf(clearHistories));
        params.add("skipItemLoad", String.valueOf(skipItemLoad.orElse(null)));
        params.add("concurrency", String.valueOf(concurrency.orElse(null)));

        List<Map.Entry<RestClient, String>> targets = new ArrayList<>();
        if (mode == Mode.EPOXY) {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/epoxy/mysql/init"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/epoxy/pg/init"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/pg/init"));  // for colocated local pg branch
        } else if (mode == Mode.SCALAR) {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/scalar/mysql/init"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/scalar/pg/init"));
        } else {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/mysql/init"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/pg/init"));
        }
        parallelPost(params, targets, "loading TPC-C databases");
    }

    public void restore(int warehouses, Mode mode) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));

        List<Map.Entry<RestClient, String>> targets = new ArrayList<>();
        if (mode == Mode.EPOXY) {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/epoxy/mysql/restore"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/epoxy/pg/restore"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/pg/restore"));
        } else if (mode == Mode.SCALAR) {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/scalar/mysql/restore"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/scalar/pg/restore"));
        } else {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/mysql/restore"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/pg/restore"));
        }

        parallelPost(params, targets, "restoring TPC-C databases");
    }

    public void dump(int warehouses, Mode mode) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));

        List<Map.Entry<RestClient, String>> targets = new ArrayList<>();
        if (mode == Mode.EPOXY) {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/epoxy/mysql/dump"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/epoxy/pg/dump"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/pg/dump"));
        } else if (mode == Mode.SCALAR) {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/scalar/mysql/dump"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/scalar/pg/dump"));
        } else {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/mysql/dump"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/pg/dump"));
        }

        parallelPost(params, targets, "dumping TPC-C databases");
    }

    public void dropTables(int warehouses, Mode mode) {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));

        if (mode == Mode.EPOXY) {
            mysqlRestClient.post().uri("/tpcc/epoxy/mysql/drop-tables").body(params).retrieve().toBodilessEntity();
            pgRestClient.post().uri("/tpcc/epoxy/pg/drop-tables").body(params).retrieve().toBodilessEntity();
            pgRestClient.post().uri("/tpcc/pg/drop-tables").body(params).retrieve().toBodilessEntity();
        } else if (mode == Mode.SCALAR) {
            mysqlRestClient.post().uri("/tpcc/scalar/mysql/drop-tables").body(params).retrieve().toBodilessEntity();
            pgRestClient.post().uri("/tpcc/scalar/pg/drop-tables").body(params).retrieve().toBodilessEntity();
        } else {
            mysqlRestClient.post().uri("/tpcc/mysql/drop-tables").body(params).retrieve().toBodilessEntity();
            pgRestClient.post().uri("/tpcc/pg/drop-tables").body(params).retrieve().toBodilessEntity();
        }
    }

    public void resetAndDump(int warehouses, Optional<Boolean> skipItemLoad, Optional<Integer> concurrency,
            Mode mode) throws Exception {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("warehouses", String.valueOf(warehouses));
        params.add("skipItemLoad", String.valueOf(skipItemLoad.orElse(null)));
        params.add("concurrency", String.valueOf(concurrency.orElse(null)));

        List<Map.Entry<RestClient, String>> targets = new ArrayList<>();
        if (mode == Mode.EPOXY) {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/epoxy/mysql/reset-and-dump"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/epoxy/pg/reset-and-dump"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/pg/reset-and-dump"));
        } else if (mode == Mode.SCALAR) {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/scalar/mysql/reset-and-dump"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/scalar/pg/reset-and-dump"));
        } else {
            targets.add(new AbstractMap.SimpleEntry<>(mysqlRestClient, "/tpcc/mysql/reset-and-dump"));
            targets.add(new AbstractMap.SimpleEntry<>(pgRestClient, "/tpcc/pg/reset-and-dump"));
        }

        parallelPost(params, targets, "resetting and dumping TPC-C databases");
    }

    public boolean doWork(Setup setup, Transaction.TxnType type, Mode mode) {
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
        switch (mode) {
            case LOCAL_TXN -> url += "-local-txn";
            case GLOBAL_TXN -> {
                switch (type) {
                    case NO, PAY -> url += "-global-txn";
                    case OS, SL, DEL -> url += "-local-txn";
                }
            }
            case TICKET -> {
                switch (type) {
                    case NO, PAY -> url += "-ticket";
                    case OS, SL, DEL -> url += "-local-txn";
                }
            }
            case NO_TXN -> { /* do nothing */ }
            default -> throw new IllegalStateException("Unexpected value: " + mode);
        }

        return call(setup, callPg, mode == Mode.TICKET, url);
    }

    private boolean call(Setup setup, boolean callPg, boolean callTicket, String url) {
        RestClient client = callPg ? pgRestClient : mysqlRestClient;
        Boolean ok;
        if (callTicket) {
            long ts = counter.incrementAndGet();
            ok = client.post().uri(url).body(new WithTicket<>(ts, setup)).retrieve().body(Boolean.class);
        } else {
            ok = client.post().uri(url).body(setup).retrieve().body(Boolean.class);
        }
        Objects.requireNonNull(ok, "TPC-C %s call response body unavailable".formatted(url));

        return ok;
    }

    private void parallelPost(MultiValueMap<String, String> params, List<Map.Entry<RestClient, String>> targets,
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
