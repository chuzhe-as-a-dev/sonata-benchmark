package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.baselines.ticket.WithTicket;
import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.BenchmarkService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Constants;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccCommonInput;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.TxnType;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Delivery;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Payment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.StockLevel;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

@Service
@Slf4j
@ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.LOAD_GENERATOR)
public class TpccWorkloadService extends BenchmarkService<TpccWorkloadService.Work> {

    private final AtomicLong ticketCounter = new AtomicLong();
    private Mix mix;
    private WorkloadSetup workloadSetup;
    private List<TerminalSetup> terminalSetups;

    public void init(Duration warmUp, Duration measure, Duration interval, int terminals,
            int pgPercentage, Mode mode, int warehouses, int partitions, int remoteItemChance,
            int newOrderPercentage, int paymentPercentage, int orderStatusPercentage, int deliveryPercentage,
            int stockLevelPercentage) {
        init(warmUp, measure, interval, pgPercentage, mode);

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

        terminalSetups = new ArrayList<>();
        workloadSetup = new WorkloadSetup(warehouses, partitions, pgPercentage, remoteItemChance);
        if (terminals < warehouses) {
            for (int warehouseId = 1; warehouseId <= terminals; warehouseId++) {
                terminalSetups.add(new TerminalSetup(warehouseId, 1, Constants.DIST_PER_WH));
            }
        } else {
            if (terminals % warehouses != 0) {
                log.warn("Warehouses (currently {}) are not evenly assigned to terminals (currently {})!", warehouses,
                        terminals);
            }

            // Copied from BenchBase:
            // We distribute terminals evenly across the warehouses. E.g. if there are 10 terminals across 7 warehouses,
            // they are distributed as 1, 1, 2, 1, 2, 1, 2
            final double terminalsPerWarehouse = (double) terminals / warehouses;
            for (int w = 0; w < warehouses; w++) {
                // Compute the number of terminals in *this* warehouse
                int lowerTerminalIndex = (int) (w * terminalsPerWarehouse);
                int upperTerminalIndex = (int) ((w + 1) * terminalsPerWarehouse);
                // protect against double rounding errors
                int warehouseId = w + 1;
                if (warehouseId == warehouses) {
                    upperTerminalIndex = terminals;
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

                        terminalSetups.add(new TerminalSetup(warehouseId, lowerDistrictId, upperDistrictId));
                    }
                } else {
                    log.warn("Too many terminals to assign unique districts for stock level transaction");

                    for (int i = 0; i < numTerminals; i++) {
                        int districtId = (int) (i * districtsPerTerminal) + 1;

                        terminalSetups.add(new TerminalSetup(warehouseId, districtId, districtId));
                    }
                }
            }
        }
    }

    @Override
    protected String runInfo() {
        return "Mode=%s, PT=%d, WH=%d, Terminals=%d".formatted(mode, workloadSetup.numPartitions(),
                workloadSetup.numWarehouses(), terminalSetups.size());
    }

    @Override
    protected Work makeWork(int workerId) {
        TerminalSetup terminalSetup = terminalSetups.get(workerId % terminalSetups.size());
        TxnType type = pickOne(mix);
        return new Work(type, makeWorkRequest(terminalSetup, type));
    }

    private TpccWorkRequest<TpccCommonInput> makeWorkRequest(TerminalSetup terminalSetup, TxnType type) {
        int warehouseId = terminalSetup.warehouseId();
        TpccCommonInput input = switch (type) {
            case NO -> NewOrder.makeInput(warehouseId,
                    workloadSetup.numWarehouses(), workloadSetup.numPartitions(), workloadSetup.remoteItemChance());
            case PAY -> cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Payment.makeInput(warehouseId,
                    workloadSetup.numWarehouses());
            case OS -> cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus.makeInput(warehouseId);
            case DEL -> cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Delivery.makeInput(warehouseId);
            case SL -> cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.StockLevel.makeInput(warehouseId,
                    terminalSetup.lowerDistrictId(), terminalSetup.upperDistrictId());
        };
        return new TpccWorkRequest<>(workloadSetup.numPartitions(), workloadSetup.pgPercentage(), input);
    }

    @Override
    protected AttemptOutcome attempt(Work work) {
        TpccWorkRequest<TpccCommonInput> request = work.request();
        TxnType type = work.type();
        String transaction = transactionPath(type);
        RestClient client;
        String url;
        Object body = request;
        if (mode == Mode.EPOXY) {
            // Epoxy's coordinator is colocated with the PostgreSQL service.
            client = pgRestClient;
            url = "/tpcc/epoxy/pg/" + transaction;
        } else if (mode == Mode.SCALAR) {
            boolean callPg = callPg(request);
            client = callPg ? pgRestClient : mysqlRestClient;
            String database = callPg ? "pg" : "mysql";
            url = "/tpcc/scalar/%s/%s".formatted(database, transaction);
        } else {
            boolean callPg = callPg(request);
            String database = callPg ? "pg" : "mysql";
            client = callPg ? pgRestClient : mysqlRestClient;
            url = "/tpcc/jdbc/%s/%s/%s".formatted(database, transaction, modePath(mode));
            body = mode == Mode.TICKET && (type == TxnType.NO || type == TxnType.PAY)
                    ? new WithTicket<>(ticketCounter.incrementAndGet(), request)
                    : request;
        }
        return attemptWorkflow(client, url, body);
    }

    private static String modePath(Mode mode) {
        return switch (mode) {
            case NO_TXN -> "no-txn";
            case LOCAL_TXN -> "local-txn";
            case GLOBAL_TXN -> "global-txn";
            case TICKET -> "ticket";
            default -> throw new IllegalStateException("Unexpected native mode: " + mode);
        };
    }

    private static String transactionPath(TxnType type) {
        return switch (type) {
            case NO -> "new-order";
            case PAY -> "payment";
            case OS -> "order-status";
            case DEL -> "delivery";
            case SL -> "stock-level";
        };
    }

    private boolean callPg(TpccWorkRequest<TpccCommonInput> request) {
        int partitionId = cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.getPartitionId(
                request.input().warehouseId(), request.numPartitions());
        return cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.atPg(partitionId,
                request.numPartitions(), request.pgPercentage());
    }

    private static boolean atPg(TpccWorkRequest<TpccCommonInput> request, int partitionId) {
        return Routines.atPg(partitionId, request.numPartitions(), request.pgPercentage());
    }

    private TxnType pickOne(Mix mix) {
        int dice = ThreadLocalRandom.current().nextInt(100);
        if (dice < mix.newOrder()) {
            return TxnType.NO;
        }
        dice -= mix.newOrder();

        if (dice < mix.payment()) {
            return TxnType.PAY;
        }
        dice -= mix.payment();

        if (dice < mix.orderStatus()) {
            return TxnType.OS;
        }
        dice -= mix.orderStatus();

        if (dice < mix.delivery()) {
            return TxnType.DEL;
        }

        return TxnType.SL;
    }

    record Work(TxnType type, TpccWorkRequest<TpccCommonInput> request) {
    }

    public record Mix(int newOrder, int payment, int orderStatus, int delivery, int stockLevel) {
        public boolean valid() {
            return this.newOrder + this.payment + this.orderStatus + this.delivery + this.stockLevel == 100;
        }
    }

    @Override
    protected List<Integer> ticketPartitions(boolean pg) {
        return IntStream.rangeClosed(1, workloadSetup.numPartitions())
                .filter(id -> cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.atPg(
                        id, workloadSetup.numPartitions(), workloadSetup.pgPercentage()) == pg)
                .boxed().toList();
    }

    private record WorkloadSetup(int numWarehouses, int numPartitions, int pgPercentage, int remoteItemChance) {
    }

    private record TerminalSetup(int warehouseId, int lowerDistrictId, int upperDistrictId) {
    }
}
