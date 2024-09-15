package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.PgEpoxyLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.PgTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder.RemoteWork;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Transaction;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy.EpoxyNewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy.EpoxyPayment;
import cn.edu.sjtu.se.ipads.sonata.epoxy.EpoxyDelegate;
import cn.edu.sjtu.se.ipads.sonata.epoxy.EpoxyTxnTemplate;
import cn.edu.sjtu.se.ipads.sonata.epoxy.PrimaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.BranchResult;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import cn.edu.sjtu.se.ipads.sonata.util.SanityCheckers;
import org.apache.commons.lang3.tuple.Pair;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class TpccEpoxyPgService extends TpccEpoxyBranchService {

    private final EpoxyDelegate epoxyDelegate;

    public TpccEpoxyPgService(PgEpoxyLoader loader, @Qualifier("pgDataSource") DataSource dataSource, PgTables tables,
            EpoxyDelegate epoxyDelegate) {
        super(loader, dataSource, tables, DbType.PG);
        this.epoxyDelegate = epoxyDelegate;
        JdbcClient jdbcClient = JdbcClient.create(dataSource);

        // Aborting uncommitted prepared only here (not every time init is called), due to sharing helpers whose life
        // span exceeds individual transactions.
        SanityCheckers.pgInitCheck(jdbcClient);
    }

    @Override
    public void init(int whCount, boolean clearHistories, boolean clearTables) {
        super.init(whCount, clearHistories, clearTables);
    }

    public void doWork(Distribution dist, Transaction.TxnType type) {
        EpoxyTxnTemplate template = genTemplate(dist, type);
        PrimaryTxnContext context = epoxyDelegate.doPgTxnPart(template);
        context.commitSecondaries(mysqlRestClient, pgRestClient);
    }

    public EpoxyTxnTemplate genTemplate(Distribution dist, Transaction.TxnType type) {
        switch (type) {
            case NO -> {
                return genNewOrder(dist);
            }
            case PAY -> {
                return genPayment(dist);
            }
//            case OS -> {
//                return genOrderStatus(dist);
//            }
//            case DEL -> {
//                return genDelivery(dist);
//            }
//            case SL -> {
//                return genStockLevel(dist);
//            }
            default -> throw new IllegalStateException("Unexpected value: " + type);
        }
    }

    public EpoxyTxnTemplate genNewOrder(Distribution dist) {
        return new EpoxyTxnTemplate() {
            enum Stage {PROLOGUE, REMOTE, EPILOGUE, DONE}

            // Prepare input at PG, even if the home warehouse is at MySQL
            final EpoxyNewOrder.Context context = newOrder.makeContext(dist.warehouseId(), dist.numWarehouses(),
                    dist.remoteItemChance());
            final List<OrderLine> remoteOrderLines = new ArrayList<>();

            Stage nextStage = Stage.PROLOGUE;
            List<RemoteWork> remoteWorks;
            int nextRemoteWork = 0;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected Pair<DbType, BranchResult> doNext() {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = Routines.atPg(dist.warehouseId(), dist.numWarehouses(), dist.pgPercentage());
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-prologue" : "/tpcc/epoxy/mysql/new-order-prologue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var typeRef = new ParameterizedTypeReference<WithBranchResult<Integer>>() {
                        };
                        var result = client.post()
                                .uri(url)
                                .body(primaryTxnContext.wrap(context))
                                .retrieve()
                                .body(typeRef);
                        Objects.requireNonNull(result, "TPC-C epoxy new-order-prologue response body unavailable");

                        if (result.branchResult().success()) {

                            if (context.remoteItems.isEmpty()) {
                                // when all local, epilogue is included in the prologue call, so we are done
                                nextStage = Stage.DONE;
                            } else {
                                // With order ID, we can now prepare remote works.
                                int warehouseId = context.warehouseId;
                                int districtId = context.districtId;
                                int orderId = result.wrapped();
                                remoteWorks = context.remoteItems.entrySet()
                                        .stream()
                                        .map((entry) -> new RemoteWork(entry.getKey(), warehouseId, districtId, orderId,
                                                entry.getValue()))
                                        .toList();

                                nextStage = Stage.REMOTE;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return Pair.of(callPg ? DbType.PG : DbType.MySQL, result.branchResult());
                    }
                    case REMOTE -> {
                        var work = remoteWorks.get(nextRemoteWork);
                        int remoteWarehouseId = work.supplierWarehouseId();
                        boolean callPg = Routines.atPg(remoteWarehouseId, dist.numWarehouses(), dist.pgPercentage());
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-remote" : "/tpcc/epoxy/mysql/new-order-remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var typeRef = new ParameterizedTypeReference<WithBranchResult<List<OrderLine>>>() {
                        };
                        var result = client.post().uri(url).body(primaryTxnContext.wrap(work)).retrieve().body(typeRef);
                        Objects.requireNonNull(result, "TPC-C epoxy new-order-remote response body unavailable");

                        if (result.branchResult().success()) {
                            remoteOrderLines.addAll(result.wrapped());
                            nextRemoteWork++;
                            if (nextRemoteWork == remoteWorks.size()) {
                                nextStage = Stage.EPILOGUE;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return Pair.of(callPg ? DbType.PG : DbType.MySQL, result.branchResult());
                    }
                    case EPILOGUE -> {
                        boolean callPg = Routines.atPg(dist.warehouseId(), dist.numWarehouses(), dist.pgPercentage());
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-epilogue" : "/tpcc/epoxy/mysql/new-order-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var result = client.post()
                                .uri(url)
                                .body(primaryTxnContext.wrap(new NewOrderEndRequest(context, remoteOrderLines)))
                                .retrieve()
                                .body(BranchResult.class);
                        Objects.requireNonNull(result, "TPC-C epoxy new-order-epilogue response body unavailable");

                        nextStage = Stage.DONE;
                        return Pair.of(callPg ? DbType.PG : DbType.MySQL, result);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }
        };
    }

    public EpoxyTxnTemplate genPayment(Distribution dist) {
        return new EpoxyTxnTemplate() {
            enum Stage {PROLOGUE, REMOTE, EPILOGUE, DONE}

            EpoxyPayment.Context context = payment.makeContext(dist.warehouseId(), dist.numWarehouses());
            Stage nextStage = Stage.PROLOGUE;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected Pair<DbType, BranchResult> doNext() {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = Routines.atPg(dist.warehouseId(), dist.numWarehouses(), dist.pgPercentage());
                        String url = callPg ? "/tpcc/epoxy/pg/payment-prologue" : "/tpcc/epoxy/mysql/payment-prologue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var typeRef = new ParameterizedTypeReference<WithBranchResult<EpoxyPayment.Context>>() {
                        };
                        var result = client.post()
                                .uri(url)
                                .body(primaryTxnContext.wrap(context))
                                .retrieve()
                                .body(typeRef);
                        Objects.requireNonNull(result, "TPC-C epoxy payment-prologue response body unavailable");

                        if (result.branchResult().success()) {
                            context = result.wrapped();
                            if (context.isLocalCustomer()) {
                                // when local, handle customer & epilogue is included in the prologue call, so we are done
                                nextStage = Stage.DONE;
                            } else {
                                nextStage = Stage.REMOTE;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return Pair.of(callPg ? DbType.PG : DbType.MySQL, result.branchResult());
                    }
                    case REMOTE -> {
                        int remoteWarehouseId = context.customerWarehouseId;
                        boolean callPg = Routines.atPg(remoteWarehouseId, dist.numWarehouses(), dist.pgPercentage());
                        String url = callPg ? "/tpcc/epoxy/pg/payment-remote" : "/tpcc/epoxy/mysql/payment-remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var typeRef = new ParameterizedTypeReference<WithBranchResult<EpoxyPayment.Context>>() {
                        };
                        var result = client.post()
                                .uri(url)
                                .body(primaryTxnContext.wrap(context))
                                .retrieve()
                                .body(typeRef);
                        Objects.requireNonNull(result, "TPC-C epoxy payment-remote response body unavailable");

                        if (result.branchResult().success()) {
                            nextStage = Stage.EPILOGUE;
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return Pair.of(callPg ? DbType.PG : DbType.MySQL, result.branchResult());
                    }
                    case EPILOGUE -> {
                        boolean callPg = Routines.atPg(dist.warehouseId(), dist.numWarehouses(), dist.pgPercentage());
                        String url = callPg ? "/tpcc/epoxy/pg/payment-epilogue" : "/tpcc/epoxy/mysql/payment-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var result = client.post()
                                .uri(url)
                                .body(primaryTxnContext.wrap(context))
                                .retrieve()
                                .body(BranchResult.class);
                        Objects.requireNonNull(result, "TPC-C epoxy payment-epilogue response body unavailable");

                        nextStage = Stage.DONE;
                        return Pair.of(callPg ? DbType.PG : DbType.MySQL, result);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }
        };
    }

//    public boolean genOrderStatus(Distribution dist, boolean callPg) {
//        String url = callPg ? "/tpcc/pg/order-status" : "/tpcc/mysql/order-status";
//        RestClient client = callPg ? pgRestClient : mysqlRestClient;
//
//        boolean ok;
//        try {
//            ok = Boolean.TRUE.equals(client.post().uri(url).body(distribution).retrieve().body(Boolean.class));
//        } catch (RestClientResponseException e) {
//            log.error("Order status transaction at a {} warehouse failed in an unknown manner",
//                    callPg ? "PostgreSQL" : "MySQL");
//            throw e;
//        }
//
//        return ok;
//    }
//
//    public boolean genDelivery(Distribution dist, boolean callPg) {
//        String url = callPg ? "/tpcc/pg/delivery" : "/tpcc/mysql/delivery";
//        RestClient client = callPg ? pgRestClient : mysqlRestClient;
//
//        boolean ok;
//        try {
//            ok = Boolean.TRUE.equals(client.post().uri(url).body(distribution).retrieve().body(Boolean.class));
//        } catch (RestClientResponseException e) {
//            log.error("Delivery transaction at a {} warehouse failed in an unknown manner",
//                    callPg ? "PostgreSQL" : "MySQL");
//            throw e;
//        }
//
//        return ok;
//    }
//
//    public boolean genStockLevel(Distribution dist, boolean callPg) {
//        String url = callPg ? "/tpcc/pg/stock-level" : "/tpcc/mysql/stock-level";
//        RestClient client = callPg ? pgRestClient : mysqlRestClient;
//
//        boolean ok;
//        try {
//            ok = Boolean.TRUE.equals(client.post().uri(url).body(distribution).retrieve().body(Boolean.class));
//        } catch (RestClientResponseException e) {
//            log.error("Stock level transaction at a {} warehouse failed in an unknown manner",
//                    callPg ? "PostgreSQL" : "MySQL");
//            throw e;
//        }
//
//        return ok;
//    }

}
