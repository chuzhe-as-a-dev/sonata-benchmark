package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.BenchmarkService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@Slf4j
public class TpccBenchmarkService extends BenchmarkService {

    private Mix mix;
    private List<Setup> setups;

    public void init(Duration warmUp, Duration measure, Duration coolDown, int concurrency, int pgPercentage, Mode mode,
            int warehouses, int partitions, int remoteItemChance, boolean clearHistories, int newOrderPercentage,
            int paymentPercentage, int orderStatusPercentage, int deliveryPercentage, int stockLevelPercentage,
            boolean initDb) {
        init(warmUp, measure, coolDown, concurrency, pgPercentage, mode);

        if (remoteItemChance < 0 || remoteItemChance > 100) {
            throw new IllegalArgumentException(
                    "remoteItemChance (currently %d) should be within [0, 100].".formatted(remoteItemChance));
        }

        Mix mix = new Mix(newOrderPercentage, paymentPercentage, orderStatusPercentage, deliveryPercentage,
                stockLevelPercentage);
        if (!mix.valid()) {
            throw new IllegalArgumentException("Transaction percentages do not add up to 100");
        }

        this.mix = mix;

        if (partitions == 0) {
            partitions = warehouses;
        }

        if (warehouses < partitions) {
            throw new IllegalArgumentException(
                    "Not enough warehouses (currently %d) to partition (currently %d)".formatted(warehouses,
                            partitions));
        }

        if (warehouses % partitions != 0) {
            log.warn("Warehouses (currently {} cannot be evenly assigned to partitions (currently {})", warehouses,
                    partitions);
        }

        if (initDb) {
            MultiValueMap<String, String> initParams = new LinkedMultiValueMap<>();
            initParams.add("warehouses", String.valueOf(warehouses));
            initParams.add("clearHistories", String.valueOf(clearHistories));
            aggregateClient.post().uri("/tpcc/init").body(initParams).retrieve().toBodilessEntity();
        }

        setups = new ArrayList<>();
        var workloadSetup = new Setup.Workload(warehouses, partitions, pgPercentage, remoteItemChance);
        if (concurrency < warehouses) {
            // Only first <concurrency> warehouses are assigned, since TPC-C requires terminals binding to fixed
            // warehouses. Note that, other warehouses might still be accessed due to remote items or remote orders.
            for (int warehouseId = 1; warehouseId <= concurrency; warehouseId++) {
                Setup setup = new Setup(new Setup.Worker(warehouseId, 1, Constants.DIST_PER_WH), workloadSetup);
                setups.add(setup);
            }
        } else {
            if (concurrency % warehouses != 0) {
                log.warn("Warehouses (currently {}) are not evenly assigned to workers (currently {})!", warehouses,
                        concurrency);
            }

            // Copied from BenchBase:
            // We distribute terminals evenly across the warehouses. E.g. if there are 10 terminals across 7 warehouses,
            // they are distributed as 1, 1, 2, 1, 2, 1, 2
            final double terminalsPerWarehouse = (double) concurrency / warehouses;
            for (int w = 0; w < warehouses; w++) {
                // Compute the number of terminals in *this* warehouse
                int lowerTerminalIndex = (int) (w * terminalsPerWarehouse);
                int upperTerminalIndex = (int) ((w + 1) * terminalsPerWarehouse);
                // protect against double rounding errors
                int warehouseId = w + 1;
                if (warehouseId == warehouses) {
                    upperTerminalIndex = concurrency;
                }
                int numTerminals = upperTerminalIndex - lowerTerminalIndex;

                double districtsPerTerminal = (double) Constants.DIST_PER_WH / numTerminals;
                if (districtsPerTerminal >= 1) {
                    for (int i = 0; i < numTerminals; i++) {
                        // Note that indexes start with 0, so we add 1 to (only) begin index to get an inclusive ID range.
                        int lowerDistrictId = (int) (i * districtsPerTerminal) + 1;
                        int upperDistrictId = (int) ((i + 1) * districtsPerTerminal);
                        if (i == numTerminals - 1) {
                            upperDistrictId = Constants.DIST_PER_WH;
                        }

                        Setup setup = new Setup(new Setup.Worker(warehouseId, lowerDistrictId, upperDistrictId),
                                workloadSetup);
                        setups.add(setup);
                    }
                } else {
                    log.warn("Too many workers to assign unique districts for stock level transaction");

                    for (int i = 0; i < numTerminals; i++) {
                        int districtId = (int) (i * districtsPerTerminal) + 1;

                        Setup setup = new Setup(new Setup.Worker(warehouseId, districtId, districtId), workloadSetup);
                        setups.add(setup);
                    }
                }
            }
        }
    }

    @Override
    protected String runInfo() {
        return "Mode=%s, PT=%d, WH=%d, Concur=%d".formatted(mode, setups.getFirst().workload().numPartitions(),
                setups.getFirst().workload().numWarehouses(), setups.size());
    }

    @Override
    protected Runnable makeWorker(int workerId, Collection<Long> successLatenciesInNs,
            Collection<Long> failureLatenciesInNs, AtomicBoolean stop, ConcurrentLinkedQueue<String> stopReasons) {
        return () -> {
            long warmUpInMs = warmUp.toMillis();
            long warmUpAndMeasureInMs = warmUp.plus(measure).toMillis();

            long startTimeInMs = System.currentTimeMillis();
            long endTimeInMs =
                    startTimeInMs + warmUp.plus(measure).plus(coolDown.minus(5, ChronoUnit.SECONDS)).toMillis();

            Transaction.TxnType nextTxn = pickOne(mix);
            long nowInMs = System.currentTimeMillis();
            while (nowInMs < endTimeInMs && !stop.get()) {
                long t0 = System.nanoTime();
                Boolean ok;

                try {
                    String url;
                    switch (mode) {
                        case NO_TXN -> url = "/tpcc/unit-of-work";
                        case LOCAL_TXN -> url = "/tpcc/unit-of-work-local-txn";
                        case GLOBAL_TXN -> {
                            // By ECO, only multi-DB txn needs additional CC
                            if ((nextTxn == Transaction.TxnType.NO || nextTxn == Transaction.TxnType.PAY)) {
                                url = "/tpcc/unit-of-work-global-txn";
                            } else {
                                url = "/tpcc/unit-of-work-local-txn";
                            }
                        }
                        case TICKET -> {
                            // For ticket methods, only multi-DB txn needs additional CC
                            if ((nextTxn == Transaction.TxnType.NO || nextTxn == Transaction.TxnType.PAY)) {
                                url = "/tpcc/unit-of-work-ticket";
                            } else {
                                url = "/tpcc/unit-of-work-local-txn";
                            }
                        }
                        case EPOXY -> url = "/tpcc/epoxy/pg/unit-of-work";
                        case SCALAR -> url = "/tpcc/scalar/pg/unit-of-work";
                        default -> throw new IllegalStateException("Unexpected value: " + mode);
                    }
                    RestClient client;

                    // For epoxy, this avoids additional rt from a mysql node to the pg node to start txn.
                    // For scalar, this makes sure coordinator is always the pg node, for a fair comparison.
                    if (mode == Mode.EPOXY || mode == Mode.SCALAR) {
                        client = pgRestClient;
                    } else {
                        client = aggregateClient;
                    }

                    ok = client.post()
                            .uri(url)
                            .body(new WorkRequest(setups.get(workerId), nextTxn))
                            .retrieve()
                            .body(Boolean.class);
                    Objects.requireNonNull(ok, "TPC-C work unit response body unavailable");
                } catch (Exception e) {
                    log.error("Worker stopped due to error: {}", e.getMessage());
                    stop.set(true);
                    stopReasons.add(e.toString());
                    break;
                }

                // Record only if *started* in measuring period.
                long latency = System.nanoTime() - t0;
                if (nowInMs - startTimeInMs > warmUpInMs & nowInMs - startTimeInMs < warmUpAndMeasureInMs) {
                    if (ok) {
                        successLatenciesInNs.add(latency);
                    } else {
                        failureLatenciesInNs.add(latency);
                    }
                }

                // Retry until success
                if (ok) {
                    nextTxn = pickOne(mix);
                }

                nowInMs = System.currentTimeMillis();
            }
        };
    }

    private Transaction.TxnType pickOne(Mix mix) {
        int dice = ThreadLocalRandom.current().nextInt(100);
        if (dice < mix.newOrder()) {
            return Transaction.TxnType.NO;
        }
        dice -= mix.newOrder();

        if (dice < mix.payment()) {
            return Transaction.TxnType.PAY;
        }
        dice -= mix.payment();

        if (dice < mix.orderStatus()) {
            return Transaction.TxnType.OS;
        }
        dice -= mix.orderStatus();

        if (dice < mix.delivery()) {
            return Transaction.TxnType.DEL;
        }

        return Transaction.TxnType.SL;
    }

    public record Mix(int newOrder, int payment, int orderStatus, int delivery, int stockLevel) {
        public boolean valid() {
            return this.newOrder + this.payment + this.orderStatus + this.delivery + this.stockLevel == 100;
        }
    }

    public record WorkRequest(Setup setup, Transaction.TxnType type) {
    }
}
