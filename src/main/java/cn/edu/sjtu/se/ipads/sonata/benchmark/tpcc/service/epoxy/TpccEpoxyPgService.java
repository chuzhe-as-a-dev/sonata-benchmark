package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.PgEpoxyLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.PgEpoxyTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder.RemoteWork;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.epoxy.EpoxyNewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.epoxy.EpoxyPayment;
import cn.edu.sjtu.se.ipads.sonata.epoxy.EpoxyTxnCallback;
import cn.edu.sjtu.se.ipads.sonata.epoxy.EpoxyTxnTemplate;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import cn.edu.sjtu.se.ipads.sonata.util.SanityCheckers;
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

    private final EpoxyTxnTemplate epoxyTxnTemplate;

    public TpccEpoxyPgService(PgEpoxyLoader loader, @Qualifier("pgDataSource") DataSource dataSource,
            PgEpoxyTables tables, EpoxyTxnTemplate epoxyTxnTemplate) {
        super(loader, dataSource, tables, DbType.PG);
        this.epoxyTxnTemplate = epoxyTxnTemplate;
        JdbcClient jdbcClient = JdbcClient.create(dataSource);

        // Aborting uncommitted prepared only here (not every time init is called), due to sharing helpers whose life
        // span exceeds individual transactions.
        SanityCheckers.pgInitCheck(jdbcClient);
    }

    @Override
    public void init(int whCount, boolean clearHistories, boolean clearTables) throws Exception {
        super.init(whCount, clearHistories, clearTables);
    }

    public void doWork(Setup setup, Transaction.TxnType type) {
        EpoxyTxnCallback callback = genTemplate(setup, type);
        epoxyTxnTemplate.execute(callback);
    }

    public EpoxyTxnCallback genTemplate(Setup setup, Transaction.TxnType type) {
        switch (type) {
            case NO -> {
                return genNewOrder(setup);
            }
            case PAY -> {
                return genPayment(setup);
            }
            case OS -> {
                return genOrderStatus(setup);
            }
            case DEL -> {
                return genDelivery(setup);
            }
            case SL -> {
                return genStockLevel(setup);
            }
            default -> throw new IllegalStateException("Unexpected value: " + type);
        }
    }

    public EpoxyTxnCallback genNewOrder(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int pgPercentage = setup.workload().pgPercentage();
        int remoteItemChance = setup.workload().remoteItemChance();

        return new EpoxyTxnCallback() {
            enum Stage {PROLOGUE, REMOTE, EPILOGUE, DONE}

            // Prepare input at PG, even if the home warehouse is at MySQL
            final EpoxyNewOrder.Context context = newOrder.makeContext(warehouseId, numWarehouses, remoteItemChance);
            final List<OrderLine> remoteOrderLines = new ArrayList<>();

            Stage nextStage = Stage.PROLOGUE;
            List<RemoteWork> remoteWorks;
            int nextRemoteWork = 0;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = Routines.atPg(warehouseId, numWarehouses, pgPercentage);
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

                        if (result.result().success()) {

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

                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case REMOTE -> {
                        var work = remoteWorks.get(nextRemoteWork);
                        int remoteWarehouseId = work.supplierWarehouseId();
                        boolean callPg = Routines.atPg(remoteWarehouseId, numWarehouses, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-remote" : "/tpcc/epoxy/mysql/new-order-remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var typeRef = new ParameterizedTypeReference<WithBranchResult<List<OrderLine>>>() {
                        };
                        var result = client.post().uri(url).body(primaryTxnContext.wrap(work)).retrieve().body(typeRef);
                        Objects.requireNonNull(result, "TPC-C epoxy new-order-remote response body unavailable");

                        if (result.result().success()) {
                            remoteOrderLines.addAll(result.wrapped());
                            nextRemoteWork++;
                            if (nextRemoteWork == remoteWorks.size()) {
                                nextStage = Stage.EPILOGUE;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case EPILOGUE -> {
                        boolean callPg = Routines.atPg(warehouseId, numWarehouses, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-epilogue" : "/tpcc/epoxy/mysql/new-order-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var result = client.post()
                                .uri(url)
                                .body(primaryTxnContext.wrap(new NewOrderEndRequest(context, remoteOrderLines)))
                                .retrieve()
                                .body(WithBranchResult.voidTypeRef);
                        Objects.requireNonNull(result, "TPC-C epoxy new-order-epilogue response body unavailable");

                        nextStage = Stage.DONE;
                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }
        };
    }

    public EpoxyTxnCallback genPayment(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int pgPercentage = setup.workload().pgPercentage();

        return new EpoxyTxnCallback() {
            enum Stage {PROLOGUE, REMOTE, EPILOGUE, DONE}

            EpoxyPayment.Context context = payment.makeContext(warehouseId, numWarehouses);
            Stage nextStage = Stage.PROLOGUE;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = Routines.atPg(warehouseId, numWarehouses, pgPercentage);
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

                        if (result.result().success()) {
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

                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case REMOTE -> {
                        int remoteWarehouseId = context.customerWarehouseId;
                        boolean callPg = Routines.atPg(remoteWarehouseId, numWarehouses, pgPercentage);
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

                        if (result.result().success()) {
                            nextStage = Stage.EPILOGUE;
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case EPILOGUE -> {
                        boolean callPg = Routines.atPg(warehouseId, numWarehouses, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment-epilogue" : "/tpcc/epoxy/mysql/payment-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var result = client.post()
                                .uri(url)
                                .body(primaryTxnContext.wrap(context))
                                .retrieve()
                                .body(WithBranchResult.voidTypeRef);
                        Objects.requireNonNull(result, "TPC-C epoxy payment-epilogue response body unavailable");

                        nextStage = Stage.DONE;
                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }
        };
    }

    public EpoxyTxnCallback genOrderStatus(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int pgPercentage = setup.workload().pgPercentage();

        return new EpoxyTxnCallback() {
            enum Stage {RUN, DONE}

            Stage nextStage = Stage.RUN;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                switch (nextStage) {
                    case RUN -> {
                        boolean callPg = Routines.atPg(warehouseId, numWarehouses, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/order-status" : "/tpcc/epoxy/mysql/order-status";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var result = client.post()
                                .uri(url)
                                .body(primaryTxnContext.wrap(warehouseId))
                                .retrieve()
                                .body(WithBranchResult.voidTypeRef);
                        Objects.requireNonNull(result, "TPC-C epoxy order-status response body unavailable");

                        nextStage = Stage.DONE;
                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }
        };
    }

    public EpoxyTxnCallback genDelivery(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int pgPercentage = setup.workload().pgPercentage();

        return new EpoxyTxnCallback() {
            enum Stage {RUN, DONE}

            Stage nextStage = Stage.RUN;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                switch (nextStage) {
                    case RUN -> {
                        boolean callPg = Routines.atPg(warehouseId, numWarehouses, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/delivery" : "/tpcc/epoxy/mysql/delivery";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var result = client.post()
                                .uri(url)
                                .body(primaryTxnContext.wrap(warehouseId))
                                .retrieve()
                                .body(WithBranchResult.voidTypeRef);
                        Objects.requireNonNull(result, "TPC-C epoxy delivery response body unavailable");

                        nextStage = Stage.DONE;
                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }
        };
    }

    public EpoxyTxnCallback genStockLevel(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int pgPercentage = setup.workload().pgPercentage();

        return new EpoxyTxnCallback() {
            enum Stage {RUN, DONE}

            Stage nextStage = Stage.RUN;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                switch (nextStage) {
                    case RUN -> {
                        boolean callPg = Routines.atPg(warehouseId, numWarehouses, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/stock-level" : "/tpcc/epoxy/mysql/stock-level";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        var result = client.post()
                                .uri(url)
                                .body(primaryTxnContext.wrap(setup.worker()))
                                .retrieve()
                                .body(WithBranchResult.voidTypeRef);
                        Objects.requireNonNull(result, "TPC-C epoxy stock-level response body unavailable");

                        nextStage = Stage.DONE;
                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }
        };
    }
}
