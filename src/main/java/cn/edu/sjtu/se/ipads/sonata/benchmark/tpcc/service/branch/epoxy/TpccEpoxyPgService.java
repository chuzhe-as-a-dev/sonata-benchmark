package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgRestorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.PgEpoxyTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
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

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.*;

@Service
public class TpccEpoxyPgService extends TpccEpoxyBranchService {

    private final EpoxyTxnTemplate epoxyTxnTemplate;

    public TpccEpoxyPgService(Loader.PgEpoxy loader, PgDumper.Epoxy dumper, PgRestorer.Epoxy restorer,
            @Qualifier("pgDataSource") DataSource dataSource, PgEpoxyTables tables, EpoxyTxnTemplate epoxyTxnTemplate) {
        super(loader, dumper, restorer, dataSource, tables, DbType.PG);
        this.epoxyTxnTemplate = epoxyTxnTemplate;

        // Aborting uncommitted prepared only here (not every time init is called), due to sharing helpers whose life
        // span exceeds individual transactions.
        SanityCheckers.pgInitCheck(JdbcClient.create(dataSource));
    }

    @Override
    public void init(int whCount, boolean clearHistories) throws Exception {
        super.init(whCount, clearHistories);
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
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int remoteItemChance = setup.workload().remoteItemChance();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallback() {
            // Prepare input at PG, even if the home warehouse is at MySQL
            final NewOrder.Context context = NewOrder.makeContext(warehouseId, numWarehouses, numPartitions,
                    remoteItemChance);
            final List<OrderLine> orderLines = new ArrayList<>();
            Stage nextStage = Stage.PROLOGUE;
            List<NewOrder.PartitionWork> remotePartitionWorks;
            int nextPartitionWork = 0;
            boolean doneOneLocalPgBranch = false;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() throws Exception {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-prologue" : "/tpcc/epoxy/mysql/new-order-prologue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<EpoxyNewOrder.PrologueResult> result;
                        var req = primaryTxnContext.wrap(context);
                        if (callPg && !doneOneLocalPgBranch && primaryColocatedPartition(partitionId)) {
                            result = newOrderPrologue(req);
                            doneOneLocalPgBranch = true;
                        } else {
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<EpoxyNewOrder.PrologueResult>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-prologue response body unavailable");
                        }

                        if (result.result().success()) {
                            if (context.partitionRemoteItems().isEmpty()) {
                                // when all partition-local, epilogue is included in the prologue call, so we are done
                                nextStage = Stage.DONE;
                            } else {
                                // With order ID, we can now prepare remote works.
                                var orderId = result.wrapped().orderId();
                                orderLines.addAll(result.wrapped().partitionLocalOrderLines());

                                int warehouseId = context.warehouseId();
                                int districtId = context.districtId();
                                remotePartitionWorks = new ArrayList<>();
                                for (var entry : context.partitionRemoteItems().entrySet()) {
                                    NewOrder.PartitionWork partitionWork = new NewOrder.PartitionWork(warehouseId,
                                            districtId, orderId, entry.getKey(), entry.getValue());
                                    remotePartitionWorks.add(partitionWork);
                                }

                                nextStage = Stage.REMOTE;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case REMOTE -> {
                        var work = remotePartitionWorks.get(nextPartitionWork);
                        int remotePartitionId = work.partitionId();
                        boolean callPg = atPg(remotePartitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-remote" : "/tpcc/epoxy/mysql/new-order-remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<List<OrderLine>> result;
                        var req = primaryTxnContext.wrap(work);
                        if (callPg && !doneOneLocalPgBranch && primaryColocatedPartition(remotePartitionId)) {
                            result = newOrderRemote(req);
                            doneOneLocalPgBranch = true;
                        } else {
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<List<OrderLine>>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-remote response body unavailable");
                        }

                        if (result.result().success()) {
                            orderLines.addAll(result.wrapped());
                            nextPartitionWork++;
                            if (nextPartitionWork == remotePartitionWorks.size()) {
                                nextStage = Stage.EPILOGUE;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case EPILOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-epilogue" : "/tpcc/epoxy/mysql/new-order-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Void> result;
                        var req = primaryTxnContext.wrap(new NewOrderEndRequest(context, orderLines));
                        if (callPg && !doneOneLocalPgBranch && primaryColocatedPartition(partitionId)) {
                            result = newOrderEpilogue(req);
                            doneOneLocalPgBranch = true;
                        } else {
                            result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.voidTypeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-epilogue response body unavailable");
                        }

                        nextStage = Stage.DONE;
                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }

            enum Stage {PROLOGUE, REMOTE, EPILOGUE, DONE}
        };
    }

    public EpoxyTxnCallback genPayment(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallback() {
            EpoxyPayment.Context context = payment.makeContext(warehouseId, numWarehouses, numPartitions);
            Stage nextStage = Stage.PROLOGUE;
            boolean doneOneLocalPgBranch = false;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() throws Exception {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment-prologue" : "/tpcc/epoxy/mysql/payment-prologue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<EpoxyPayment.Context> result;
                        var req = primaryTxnContext.wrap(context);
                        if (callPg && !doneOneLocalPgBranch && primaryColocatedPartition(partitionId)) {
                            result = paymentPrologue(req);
                            doneOneLocalPgBranch = true;
                        } else {
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<EpoxyPayment.Context>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-prologue response body unavailable");
                        }

                        if (result.result().success()) {
                            if (context.isPartitionLocalCustomer()) {
                                // when local, handle customer & epilogue is included in the prologue call, so we are done
                                nextStage = Stage.DONE;
                            } else {
                                context = result.wrapped();  // assign after checking partition-locality!
                                nextStage = Stage.REMOTE;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case REMOTE -> {
                        boolean callPg = atPg(context.customerPartitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment-remote" : "/tpcc/epoxy/mysql/payment-remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<EpoxyPayment.Context> result;
                        var req = primaryTxnContext.wrap(context);
                        if (callPg && !doneOneLocalPgBranch && primaryColocatedPartition(context.customerPartitionId)) {
                            result = paymentRemote(req);
                            doneOneLocalPgBranch = true;
                        } else {
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<EpoxyPayment.Context>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-remote response body unavailable");
                        }

                        if (result.result().success()) {
                            context = result.wrapped();
                            nextStage = Stage.EPILOGUE;
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case EPILOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment-epilogue" : "/tpcc/epoxy/mysql/payment-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Void> result;
                        var req = primaryTxnContext.wrap(context);
                        if (callPg && !doneOneLocalPgBranch && primaryColocatedPartition(partitionId)) {
                            result = paymentEpilogue(req);
                            doneOneLocalPgBranch = true;
                        } else {
                            result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.voidTypeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-epilogue response body unavailable");
                        }

                        nextStage = Stage.DONE;
                        return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }

            enum Stage {PROLOGUE, REMOTE, EPILOGUE, DONE}
        };
    }

    public EpoxyTxnCallback genOrderStatus(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallback() {
            boolean done = false;

            @Override
            protected boolean hasNext() {
                return !done;
            }

            @Override
            protected WithBranchResult<DbType> doNext() throws Exception {
                if (done) {
                    throw new RuntimeException("Business logic already finished");
                }
                boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                String url = callPg ? "/tpcc/epoxy/pg/order-status" : "/tpcc/epoxy/mysql/order-status";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                var req = primaryTxnContext.wrap(warehouseId);
                if (callPg && primaryColocatedPartition(partitionId)) {
                    result = orderStatus(req);
                } else {
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.voidTypeRef);
                    Objects.requireNonNull(result, "TPC-C epoxy order-status response body unavailable");
                }

                done = true;
                return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    public EpoxyTxnCallback genDelivery(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallback() {
            boolean done = false;

            @Override
            protected boolean hasNext() {
                return !done;
            }

            @Override
            protected WithBranchResult<DbType> doNext() throws Exception {
                if (done) {
                    throw new RuntimeException("Business logic already finished");
                }
                boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                String url = callPg ? "/tpcc/epoxy/pg/delivery" : "/tpcc/epoxy/mysql/delivery";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                var req = primaryTxnContext.wrap(warehouseId);
                if (callPg && primaryColocatedPartition(partitionId)) {
                    result = delivery(req);
                } else {
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.voidTypeRef);
                    Objects.requireNonNull(result, "TPC-C epoxy delivery response body unavailable");
                }

                done = true;
                return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    public EpoxyTxnCallback genStockLevel(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallback() {
            boolean done = false;

            @Override
            protected boolean hasNext() {
                return !done;
            }

            @Override
            protected WithBranchResult<DbType> doNext() throws Exception {
                if (done) {
                    throw new RuntimeException("Business logic already finished");
                }

                boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                String url = callPg ? "/tpcc/epoxy/pg/stock-level" : "/tpcc/epoxy/mysql/stock-level";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                var req = primaryTxnContext.wrap(setup.worker());
                if (callPg && primaryColocatedPartition(partitionId)) {
                    result = stockLevel(req);
                } else {
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.voidTypeRef);
                    Objects.requireNonNull(result, "TPC-C epoxy stock-level response body unavailable");
                }

                done = true;
                return result.result().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }
}
