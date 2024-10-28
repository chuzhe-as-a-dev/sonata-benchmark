package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.EpoxyProperties;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.*;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgRestorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.PgEpoxyTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.PgTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.*;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import cn.edu.sjtu.se.ipads.sonata.util.Routines;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.*;

@Service
public class TpccEpoxyPgService extends TpccEpoxyBranchService {

    private final NewOrder newOrder;
    private final Payment payment;
    private final Delivery delivery;
    private final OrderStatus orderStatus;
    private final StockLevel stockLevel;

    private final EpoxyTxnTemplate epoxyTxnTemplate;
    private final EpoxyProperties epoxyProperties;

    public TpccEpoxyPgService(Loader.PgEpoxy loader, PgDumper.Epoxy dumper, PgRestorer.Epoxy restorer,
            @Qualifier("pgDataSource") DataSource dataSource,
            @Qualifier("pgTxManager") PlatformTransactionManager transactionManager, PgEpoxyTables epoxyTables,
            EpoxyTxnTemplate epoxyTxnTemplate, PgTables ordinaryTables, EpoxyProperties epoxyProperties) {
        super(transactionManager, loader, dumper, restorer, dataSource, epoxyTables, DbType.PG);

        // for local colocated branches
        this.newOrder = new NewOrder(ordinaryTables, dataSource);
        this.payment = new Payment(ordinaryTables, dataSource);
        this.delivery = new Delivery(ordinaryTables, dataSource);
        this.orderStatus = new OrderStatus(ordinaryTables, dataSource);
        this.stockLevel = new StockLevel(ordinaryTables, dataSource);

        this.epoxyTxnTemplate = epoxyTxnTemplate;
        this.epoxyProperties = epoxyProperties;

        // Aborting uncommitted prepared only here (not every time init is called), due to sharing helpers whose life
        // span exceeds individual transactions.
        Routines.cleanPgXaTxns(JdbcClient.create(dataSource));
    }

    @Override
    public void init(int whCount, boolean clearHistories) throws Exception {
        super.init(whCount, clearHistories);
    }

    public void doWork(Setup setup, Transaction.TxnType type) {
        EpoxyTxnCallbackV2 callback = genCallbackV2(setup, type);

        boolean readOnlyExecuted = false;
        if ((type == Transaction.TxnType.OS || type == Transaction.TxnType.SL) &&
            epoxyProperties.isReadOnlyOptimized()) {
            readOnlyExecuted = epoxyTxnTemplate.executeReadOnlyV2(callback);
        }

        if (!readOnlyExecuted) {
            epoxyTxnTemplate.executeV2(callback);
        }
    }

    public EpoxyTxnCallbackV2 genCallbackV2(Setup setup, Transaction.TxnType type) {
        switch (type) {
            case NO -> {
                return genNewOrderV2(setup);
            }
            case PAY -> {
                return genPaymentV2(setup);
            }
            case OS -> {
                return genOrderStatusV2(setup);
            }
            case DEL -> {
                return genDeliveryV2(setup);
            }
            case SL -> {
                return genStockLevelV2(setup);
            }
            default -> throw new IllegalStateException("Unexpected value: " + type);
        }
    }

    public EpoxyTxnRoCallback genRoCallback(Setup setup, Transaction.TxnType type, WithTxnContext.TxnContext latest) {
        switch (type) {
            case OS -> {
                return genRoOrderStatus(setup, latest);
            }
            case SL -> {
                return genRoStockLevel(setup, latest);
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

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-prologue" : "/tpcc/epoxy/mysql/new-order-prologue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<NewOrder.PrologueResult> result;
                        if (callPg && primaryColocatedPartition(partitionId)) {
                            NewOrder.PrologueResult prologueResult;
                            try {
                                prologueResult = newOrder.prologue(context);
                                if (context.partitionRemoteItems().isEmpty()) {
                                    newOrder.epilogue(context, prologueResult.partitionLocalOrderLines());
                                }
                                result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(prologueResult);
                            } catch (ItemNotFoundException e) {
                                // only handle app errors, db failures is handled by epoxy template
                                result = WithBranchResult.BranchResult.EMPTY_FAILURE.wrap(null);
                            }
                        } else {
                            var req = primaryTxnContext.wrap(context);
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<NewOrder.PrologueResult>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-prologue response body unavailable");
                        }

                        if (result.branchResult().success()) {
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

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case REMOTE -> {
                        var work = remotePartitionWorks.get(nextPartitionWork);
                        int remotePartitionId = work.partitionId();
                        boolean callPg = atPg(remotePartitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-remote" : "/tpcc/epoxy/mysql/new-order-remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<List<OrderLine>> result;
                        if (callPg && primaryColocatedPartition(remotePartitionId)) {
                            List<OrderLine> orderLines;
                            try {
                                orderLines = newOrder.handlePartitionItems(work.orderWarehouseId(),
                                        work.orderDistrictId(), work.orderId(), work.warehouseItems());
                                result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(orderLines);
                            } catch (ItemNotFoundException e) {
                                result = WithBranchResult.BranchResult.EMPTY_FAILURE.wrap(null);
                            }
                        } else {
                            var req = primaryTxnContext.wrap(work);
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<List<OrderLine>>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-remote response body unavailable");
                        }

                        if (result.branchResult().success()) {
                            orderLines.addAll(result.wrapped());
                            nextPartitionWork++;
                            if (nextPartitionWork == remotePartitionWorks.size()) {
                                nextStage = Stage.EPILOGUE;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case EPILOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-epilogue" : "/tpcc/epoxy/mysql/new-order-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Void> result;
                        if (callPg && primaryColocatedPartition(partitionId)) {
                            newOrder.epilogue(context, orderLines);
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                        } else {
                            var req = primaryTxnContext.wrap(new NewOrderEndRequest(context, orderLines));
                            result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-epilogue response body unavailable");
                        }

                        nextStage = Stage.DONE;
                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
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
            Payment.Context context = Payment.makeContext(warehouseId, numWarehouses, numPartitions);
            Stage nextStage = Stage.PROLOGUE;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment-prologue" : "/tpcc/epoxy/mysql/payment-prologue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Payment.Context> result;
                        if (callPg && primaryColocatedPartition(partitionId)) {
                            Payment.Context context_ = payment.prologue(context);
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(context_);
                        } else {
                            var req = primaryTxnContext.wrap(context);
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<Payment.Context>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-prologue response body unavailable");
                        }

                        if (result.branchResult().success()) {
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

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case REMOTE -> {
                        boolean callPg = atPg(context.customerPartitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment-remote" : "/tpcc/epoxy/mysql/payment-remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Payment.Context> result;
                        if (callPg && primaryColocatedPartition(context.customerPartitionId)) {
                            int districtId = context.districtId;
                            float paymentAmount = context.paymentAmount;
                            int customerDistrictId = context.customerDistrictId;
                            int customerWarehouseId = context.customerWarehouseId;

                            var customer = payment.handleCustomer(customerWarehouseId, customerDistrictId,
                                    paymentAmount, warehouseId, districtId);
                            context.customerId = customer.c_id;
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(context);
                        } else {
                            var req = primaryTxnContext.wrap(context);
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<Payment.Context>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-remote response body unavailable");
                        }

                        if (result.branchResult().success()) {
                            context = result.wrapped();
                            nextStage = Stage.EPILOGUE;
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case EPILOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment-epilogue" : "/tpcc/epoxy/mysql/payment-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Void> result;
                        if (callPg && primaryColocatedPartition(partitionId)) {
                            payment.epilogue(context);
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                        } else {
                            var req = primaryTxnContext.wrap(context);
                            result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-epilogue response body unavailable");
                        }

                        nextStage = Stage.DONE;
                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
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
            protected WithBranchResult<DbType> doNext() {
                if (done) {
                    throw new RuntimeException("Business logic already finished");
                }
                boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                String url = callPg ? "/tpcc/epoxy/pg/order-status" : "/tpcc/epoxy/mysql/order-status";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                if (callPg && primaryColocatedPartition(partitionId)) {
                    orderStatus.run(warehouseId);
                    result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                } else {
                    var req = primaryTxnContext.wrap(warehouseId);
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                    Objects.requireNonNull(result, "TPC-C epoxy order-status response body unavailable");
                }

                done = true;
                return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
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
            protected WithBranchResult<DbType> doNext() {
                if (done) {
                    throw new RuntimeException("Business logic already finished");
                }
                boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                String url = callPg ? "/tpcc/epoxy/pg/delivery" : "/tpcc/epoxy/mysql/delivery";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                if (callPg && primaryColocatedPartition(partitionId)) {
                    delivery.run(warehouseId);
                    result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                } else {
                    var req = primaryTxnContext.wrap(warehouseId);
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                    Objects.requireNonNull(result, "TPC-C epoxy delivery response body unavailable");
                }

                done = true;
                return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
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
            protected WithBranchResult<DbType> doNext() {
                if (done) {
                    throw new RuntimeException("Business logic already finished");
                }

                boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                String url = callPg ? "/tpcc/epoxy/pg/stock-level" : "/tpcc/epoxy/mysql/stock-level";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                if (callPg && primaryColocatedPartition(partitionId)) {
                    int lowerDistrictId = setup.worker().lowerDistrictId();
                    int upperDistrictId = setup.worker().upperDistrictId();
                    stockLevel.run(warehouseId, lowerDistrictId, upperDistrictId);
                    result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                } else {
                    var req = primaryTxnContext.wrap(setup.worker());
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                    Objects.requireNonNull(result, "TPC-C epoxy stock-level response body unavailable");
                }

                done = true;
                return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    public EpoxyTxnRoCallback genRoOrderStatus(Setup setup, WithTxnContext.TxnContext latest) {
        int warehouseId = setup.worker().warehouseId();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnRoCallback(latest) {
            boolean done = false;

            @Override
            protected boolean hasNext() {
                return !done;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                if (done) {
                    throw new RuntimeException("Business logic already finished");
                }
                boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                String url = callPg ? "/tpcc/epoxy/pg/order-status" : "/tpcc/epoxy/mysql/order-status";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                if (callPg && primaryColocatedPartition(partitionId)) {
                    orderStatus.run(warehouseId);
                    result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                } else {
                    var req = txnContext.wrap(warehouseId);
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                    Objects.requireNonNull(result, "TPC-C epoxy order-status response body unavailable");
                }

                done = true;
                return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    public EpoxyTxnRoCallback genRoStockLevel(Setup setup, WithTxnContext.TxnContext latest) {
        int warehouseId = setup.worker().warehouseId();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnRoCallback(latest) {
            boolean done = false;

            @Override
            protected boolean hasNext() {
                return !done;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                if (done) {
                    throw new RuntimeException("Business logic already finished");
                }

                boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                String url = callPg ? "/tpcc/epoxy/pg/stock-level" : "/tpcc/epoxy/mysql/stock-level";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                if (callPg && primaryColocatedPartition(partitionId)) {
                    int lowerDistrictId = setup.worker().lowerDistrictId();
                    int upperDistrictId = setup.worker().upperDistrictId();
                    stockLevel.run(warehouseId, lowerDistrictId, upperDistrictId);
                    result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                } else {
                    var req = latest.wrap(setup.worker());
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                    Objects.requireNonNull(result, "TPC-C epoxy stock-level response body unavailable");
                }

                done = true;
                return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    public EpoxyTxnCallbackV2 genNewOrderV2(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int remoteItemChance = setup.workload().remoteItemChance();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallbackV2() {
            // Prepare input at PG, even if the home warehouse is at MySQL
            final NewOrder.Context context = NewOrder.makeContext(warehouseId, numWarehouses, numPartitions,
                    remoteItemChance);
            final List<OrderLine> orderLines = new ArrayList<>();
            Stage nextStage = Stage.PROLOGUE;
            List<NewOrder.PartitionWork> remotePartitionWorks;
            int nextPartitionWork = 0;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-prologue" : "/tpcc/epoxy/mysql/new-order-prologue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<NewOrder.PrologueResult> result;
                        if (callPg && primaryColocatedPartition(partitionId)) {
                            NewOrder.PrologueResult prologueResult;
                            try {
                                prologueResult = newOrder.prologue(context);
                                if (context.partitionRemoteItems().isEmpty()) {
                                    newOrder.epilogue(context, prologueResult.partitionLocalOrderLines());
                                }
                                result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(prologueResult);
                            } catch (ItemNotFoundException e) {
                                // only handle app errors, db failures is handled by epoxy template
                                result = WithBranchResult.BranchResult.EMPTY_FAILURE.wrap(null);
                            }
                        } else {
                            var req = txnContext.wrap(context);
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<NewOrder.PrologueResult>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-prologue response body unavailable");
                        }

                        if (result.branchResult().success()) {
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

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case REMOTE -> {
                        var work = remotePartitionWorks.get(nextPartitionWork);
                        int remotePartitionId = work.partitionId();
                        boolean callPg = atPg(remotePartitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-remote" : "/tpcc/epoxy/mysql/new-order-remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<List<OrderLine>> result;
                        if (callPg && primaryColocatedPartition(remotePartitionId)) {
                            List<OrderLine> orderLines;
                            try {
                                orderLines = newOrder.handlePartitionItems(work.orderWarehouseId(),
                                        work.orderDistrictId(), work.orderId(), work.warehouseItems());
                                result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(orderLines);
                            } catch (ItemNotFoundException e) {
                                result = WithBranchResult.BranchResult.EMPTY_FAILURE.wrap(null);
                            }
                        } else {
                            var req = txnContext.wrap(work);
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<List<OrderLine>>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-remote response body unavailable");
                        }

                        if (result.branchResult().success()) {
                            orderLines.addAll(result.wrapped());
                            nextPartitionWork++;
                            if (nextPartitionWork == remotePartitionWorks.size()) {
                                nextStage = Stage.EPILOGUE;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case EPILOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order-epilogue" : "/tpcc/epoxy/mysql/new-order-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Void> result;
                        if (callPg && primaryColocatedPartition(partitionId)) {
                            newOrder.epilogue(context, orderLines);
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                        } else {
                            var req = txnContext.wrap(new NewOrderEndRequest(context, orderLines));
                            result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-epilogue response body unavailable");
                        }

                        nextStage = Stage.DONE;
                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }

            enum Stage {PROLOGUE, REMOTE, EPILOGUE, DONE}
        };
    }

    public EpoxyTxnCallbackV2 genPaymentV2(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallbackV2() {
            Payment.Context context = Payment.makeContext(warehouseId, numWarehouses, numPartitions);
            Stage nextStage = Stage.PROLOGUE;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment-prologue" : "/tpcc/epoxy/mysql/payment-prologue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Payment.Context> result;
                        if (callPg && primaryColocatedPartition(partitionId)) {
                            Payment.Context context_ = payment.prologue(context);
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(context_);
                        } else {
                            var req = txnContext.wrap(context);
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<Payment.Context>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-prologue response body unavailable");
                        }

                        if (result.branchResult().success()) {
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

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case REMOTE -> {
                        boolean callPg = atPg(context.customerPartitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment-remote" : "/tpcc/epoxy/mysql/payment-remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Payment.Context> result;
                        if (callPg && primaryColocatedPartition(context.customerPartitionId)) {
                            int districtId = context.districtId;
                            float paymentAmount = context.paymentAmount;
                            int customerDistrictId = context.customerDistrictId;
                            int customerWarehouseId = context.customerWarehouseId;

                            var customer = payment.handleCustomer(customerWarehouseId, customerDistrictId,
                                    paymentAmount, warehouseId, districtId);
                            context.customerId = customer.c_id;
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(context);
                        } else {
                            var req = txnContext.wrap(context);
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<Payment.Context>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-remote response body unavailable");
                        }

                        if (result.branchResult().success()) {
                            context = result.wrapped();
                            nextStage = Stage.EPILOGUE;
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case EPILOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment-epilogue" : "/tpcc/epoxy/mysql/payment-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Void> result;
                        if (callPg && primaryColocatedPartition(partitionId)) {
                            payment.epilogue(context);
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                        } else {
                            var req = txnContext.wrap(context);
                            result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-epilogue response body unavailable");
                        }

                        nextStage = Stage.DONE;
                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }

            enum Stage {PROLOGUE, REMOTE, EPILOGUE, DONE}
        };
    }

    public EpoxyTxnCallbackV2 genOrderStatusV2(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallbackV2() {
            boolean done = false;

            @Override
            protected boolean hasNext() {
                return !done;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                if (done) {
                    throw new RuntimeException("Business logic already finished");
                }
                boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                String url = callPg ? "/tpcc/epoxy/pg/order-status" : "/tpcc/epoxy/mysql/order-status";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                if (callPg && primaryColocatedPartition(partitionId)) {
                    orderStatus.run(warehouseId);
                    result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                } else {
                    var req = txnContext.wrap(warehouseId);
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                    Objects.requireNonNull(result, "TPC-C epoxy order-status response body unavailable");
                }

                done = true;
                return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    public EpoxyTxnCallbackV2 genDeliveryV2(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallbackV2() {
            boolean done = false;

            @Override
            protected boolean hasNext() {
                return !done;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                if (done) {
                    throw new RuntimeException("Business logic already finished");
                }
                boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                String url = callPg ? "/tpcc/epoxy/pg/delivery" : "/tpcc/epoxy/mysql/delivery";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                if (callPg && primaryColocatedPartition(partitionId)) {
                    delivery.run(warehouseId);
                    result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                } else {
                    var req = txnContext.wrap(warehouseId);
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                    Objects.requireNonNull(result, "TPC-C epoxy delivery response body unavailable");
                }

                done = true;
                return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    public EpoxyTxnCallbackV2 genStockLevelV2(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallbackV2() {
            boolean done = false;

            @Override
            protected boolean hasNext() {
                return !done;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                if (done) {
                    throw new RuntimeException("Business logic already finished");
                }

                boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                String url = callPg ? "/tpcc/epoxy/pg/stock-level" : "/tpcc/epoxy/mysql/stock-level";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                if (callPg && primaryColocatedPartition(partitionId)) {
                    int lowerDistrictId = setup.worker().lowerDistrictId();
                    int upperDistrictId = setup.worker().upperDistrictId();
                    stockLevel.run(warehouseId, lowerDistrictId, upperDistrictId);
                    result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                } else {
                    var req = txnContext.wrap(setup.worker());
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                    Objects.requireNonNull(result, "TPC-C epoxy stock-level response body unavailable");
                }

                done = true;
                return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

}
