package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.EpoxyProperties;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.EpoxyTxnCallbackV2;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.EpoxyTxnTemplate;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.PgEpoxyTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.PgTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.TxnType;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc.JdbcDelivery;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc.JdbcNewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc.JdbcOrderStatus;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc.JdbcPayment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.jdbc.JdbcStockLevel;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Delivery;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Payment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.StockLevel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.*;

@Service
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
public class TpccEpoxyPgService extends TpccEpoxyServiceBase {

    private final JdbcNewOrder jdbcNewOrder;
    private final JdbcPayment jdbcPayment;
    private final JdbcDelivery jdbcDelivery;
    private final JdbcOrderStatus jdbcOrderStatus;
    private final JdbcStockLevel jdbcStockLevel;

    private final EpoxyTxnTemplate epoxyTxnTemplate;
    private final EpoxyProperties epoxyProperties;

    public TpccEpoxyPgService(@Qualifier("pgDataSource") DataSource dataSource,
            @Qualifier("pgTxManager") PlatformTransactionManager transactionManager, PgEpoxyTables epoxyTables,
            EpoxyTxnTemplate epoxyTxnTemplate, PgTables ordinaryTables, EpoxyProperties epoxyProperties) {
        super(transactionManager, dataSource, epoxyTables, DbType.PG);

        // for local colocated branches
        this.jdbcNewOrder = new JdbcNewOrder(ordinaryTables, dataSource);
        this.jdbcPayment = new JdbcPayment(ordinaryTables, dataSource);
        this.jdbcDelivery = new JdbcDelivery(ordinaryTables, dataSource);
        this.jdbcOrderStatus = new JdbcOrderStatus(ordinaryTables, dataSource);
        this.jdbcStockLevel = new JdbcStockLevel(ordinaryTables, dataSource);

        this.epoxyTxnTemplate = epoxyTxnTemplate;
        this.epoxyProperties = epoxyProperties;
    }

    public void doNewOrder(TpccWorkRequest<NewOrder.Input> request) {
        execute(TxnType.NO, genNewOrderV2(request));
    }

    public void doPayment(TpccWorkRequest<Payment.Input> request) {
        execute(TxnType.PAY, genPaymentV2(request));
    }

    public void doOrderStatus(TpccWorkRequest<OrderStatus.Input> request) {
        execute(TxnType.OS, genOrderStatusV2(request));
    }

    public void doDelivery(TpccWorkRequest<Delivery.Input> request) {
        execute(TxnType.DEL, genDeliveryV2(request));
    }

    public void doStockLevel(TpccWorkRequest<StockLevel.Input> request) {
        execute(TxnType.SL, genStockLevelV2(request));
    }

    private void execute(TxnType type, EpoxyTxnCallbackV2 callback) {
        boolean readOnlyExecuted = false;
        if ((type == TxnType.OS || type == TxnType.SL) &&
            epoxyProperties.readOnlyOptimized()) {
            readOnlyExecuted = epoxyTxnTemplate.executeReadOnlyV2(callback);
        }

        if (!readOnlyExecuted) {
            epoxyTxnTemplate.executeV2(callback);
        }
    }

    public EpoxyTxnCallbackV2 genNewOrderV2(TpccWorkRequest<NewOrder.Input> request) {
        int warehouseId = request.input().warehouseId();
        int numPartitions = request.numPartitions();
        int pgPercentage = request.pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallbackV2() {
            final NewOrder.Input input = request.input();
            final NewOrder.PrologueInput prologueInput = NewOrder.makePrologueInput(input);
            final List<OrderLine> orderLines = new ArrayList<>();
            Stage nextStage = Stage.PROLOGUE;
            List<NewOrder.PartitionItemsWork> partitionItemsWorks;
            int nextPartitionItemsWork = 0;

            @Override
            protected boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            protected WithBranchResult<DbType> doNext() {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order/initial" : "/tpcc/epoxy/mysql/new-order/initial";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;
                        boolean callHomeBranchRemotely = !(callPg && epoxyProperties.colocatingOnePgBranch() &&
                                                           primaryColocatedPartition(partitionId));

                        WithBranchResult<NewOrder.PrologueResult> result;
                        if (!callHomeBranchRemotely) {
                            NewOrder.PrologueResult localResult;
                            try {
                                localResult = jdbcNewOrder.prologue(prologueInput);
                                result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(localResult);
                            } catch (ItemNotFoundException e) {
                                // only handle app errors, db failures is handled by epoxy template
                                result = WithBranchResult.BranchResult.EMPTY_EXPECTED_FAILURE.wrap(null);
                            }
                        } else {
                            var req = txnContext.wrap(prologueInput);
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<NewOrder.PrologueResult>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-home response body unavailable");
                        }

                        if (result.branchResult().success()) {
                            if (!prologueInput.hasPartitionRemoteItems()) {
                                if (callHomeBranchRemotely) {
                                    // The remote home-branch call also completes the epilogue to avoid another RTT.
                                    nextStage = Stage.DONE;
                                } else {
                                    orderLines.addAll(result.wrapped().partitionLocalOrderLines());
                                    nextStage = Stage.EPILOGUE;
                                }
                            } else {
                                // With order ID, we can now prepare remote works.
                                var orderId = result.wrapped().orderId();
                                orderLines.addAll(result.wrapped().partitionLocalOrderLines());
                                partitionItemsWorks = NewOrder.makePartitionItemsWork(input, orderId);

                                nextStage = Stage.REMOTE_ITEMS;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case REMOTE_ITEMS -> {
                        NewOrder.PartitionItemsWork work = partitionItemsWorks.get(nextPartitionItemsWork);
                        NewOrder.PartitionItemsInput partitionItemsInput = work.input();
                        int partitionItemsPartitionId = work.partitionId();
                        boolean callPg = atPg(partitionItemsPartitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order/remote" : "/tpcc/epoxy/mysql/new-order/remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<NewOrder.PartitionItemsResult> result;
                        if (callPg && epoxyProperties.colocatingOnePgBranch() &&
                            primaryColocatedPartition(partitionItemsPartitionId)) {
                            try {
                                var partitionOrderLines = jdbcNewOrder.handlePartitionItems(
                                        partitionItemsInput.orderWarehouseId(),
                                        partitionItemsInput.orderDistrictId(), partitionItemsInput.orderId(),
                                        partitionItemsInput.warehouseItems());
                                result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(
                                        new NewOrder.PartitionItemsResult(partitionOrderLines));
                            } catch (ItemNotFoundException e) {
                                result = WithBranchResult.BranchResult.EMPTY_EXPECTED_FAILURE.wrap(null);
                            }
                        } else {
                            var req = txnContext.wrap(partitionItemsInput);
                            var typeRef = new ParameterizedTypeReference<
                                    WithBranchResult<NewOrder.PartitionItemsResult>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-remote response body unavailable");
                        }

                        if (result.branchResult().success()) {
                            orderLines.addAll(result.wrapped().orderLines());
                            nextPartitionItemsWork++;
                            if (nextPartitionItemsWork == partitionItemsWorks.size()) {
                                nextStage = Stage.EPILOGUE;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case EPILOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/new-order/epilogue" : "/tpcc/epoxy/mysql/new-order/epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Void> result;
                        if (callPg && epoxyProperties.colocatingOnePgBranch() &&
                            primaryColocatedPartition(partitionId)) {
                            jdbcNewOrder.epilogue(new NewOrder.EpilogueInput(input.warehouseId(), orderLines));
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                        } else {
                            var req = txnContext.wrap(new NewOrder.EpilogueInput(input.warehouseId(), orderLines));
                            result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                            Objects.requireNonNull(result, "TPC-C epoxy new-order-epilogue response body unavailable");
                        }

                        nextStage = Stage.DONE;
                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }

            enum Stage {PROLOGUE, REMOTE_ITEMS, EPILOGUE, DONE}
        };
    }

    public EpoxyTxnCallbackV2 genPaymentV2(TpccWorkRequest<Payment.Input> request) {
        int warehouseId = request.input().warehouseId();
        int numPartitions = request.numPartitions();
        int pgPercentage = request.pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new EpoxyTxnCallbackV2() {
            final Payment.PrologueInput input = Payment.makePrologueInput(request.input(),
                    numPartitions);
            Payment.PrologueResult prologueResult;
            Payment.CustomerHandlingResult customerHandlingResult;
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
                        String url = callPg ? "/tpcc/epoxy/pg/payment/initial" : "/tpcc/epoxy/mysql/payment/initial";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;
                        boolean callHomeBranchRemotely = !(callPg && epoxyProperties.colocatingOnePgBranch() &&
                                                           primaryColocatedPartition(partitionId));

                        WithBranchResult<Payment.PrologueResult> result;
                        if (!callHomeBranchRemotely) {
                            Payment.PrologueResult localResult = jdbcPayment.prologue(input);
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(localResult);
                        } else {
                            var req = txnContext.wrap(input);
                            var typeRef = new ParameterizedTypeReference<WithBranchResult<Payment.PrologueResult>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-home response body unavailable");
                        }

                        if (result.branchResult().success()) {
                            if (input.partitionLocalCustomer()) {
                                if (callHomeBranchRemotely) {
                                    // The remote home-branch call also completes the epilogue to avoid another RTT.
                                    nextStage = Stage.DONE;
                                } else {
                                    prologueResult = result.wrapped();
                                    customerHandlingResult = prologueResult.partitionLocalCustomerResult();
                                    nextStage = Stage.EPILOGUE;
                                }
                            } else {
                                prologueResult = result.wrapped();
                                nextStage = Stage.REMOTE_CUSTOMER;
                            }
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case REMOTE_CUSTOMER -> {
                        boolean callPg = atPg(input.customerPartitionId(), numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment/remote" : "/tpcc/epoxy/mysql/payment/remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        Payment.CustomerHandlingInput customerHandlingInput =
                                Payment.makeCustomerHandlingInput(input);
                        WithBranchResult<Payment.CustomerHandlingResult> result;
                        if (callPg && epoxyProperties.colocatingOnePgBranch() &&
                            primaryColocatedPartition(input.customerPartitionId())) {
                            Payment.CustomerHandlingResult localCustomerHandlingResult =
                                    jdbcPayment.handleCustomer(customerHandlingInput);
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(localCustomerHandlingResult);
                        } else {
                            var req = txnContext.wrap(customerHandlingInput);
                            var typeRef = new ParameterizedTypeReference<
                                    WithBranchResult<Payment.CustomerHandlingResult>>() {
                            };
                            result = client.post().uri(url).body(req).retrieve().body(typeRef);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-remote response body unavailable");
                        }

                        if (result.branchResult().success()) {
                            customerHandlingResult = result.wrapped();
                            nextStage = Stage.EPILOGUE;
                        } else {
                            nextStage = Stage.DONE;
                        }

                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    case EPILOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/epoxy/pg/payment/epilogue" : "/tpcc/epoxy/mysql/payment/epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithBranchResult<Void> result;
                        if (callPg && epoxyProperties.colocatingOnePgBranch() &&
                            primaryColocatedPartition(partitionId)) {
                            jdbcPayment.epilogue(Payment.makeEpilogueInput(input, prologueResult, customerHandlingResult));
                            result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                        } else {
                            var req = txnContext.wrap(
                                    Payment.makeEpilogueInput(input, prologueResult, customerHandlingResult));
                            result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                            Objects.requireNonNull(result, "TPC-C epoxy payment-epilogue response body unavailable");
                        }

                        nextStage = Stage.DONE;
                        return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }

            enum Stage {PROLOGUE, REMOTE_CUSTOMER, EPILOGUE, DONE}
        };
    }

    public EpoxyTxnCallbackV2 genOrderStatusV2(TpccWorkRequest<OrderStatus.Input> request) {
        int warehouseId = request.input().warehouseId();
        int numPartitions = request.numPartitions();
        int pgPercentage = request.pgPercentage();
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
                String url = callPg ? "/tpcc/epoxy/pg/order-status/initial" : "/tpcc/epoxy/mysql/order-status/initial";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                if (callPg && epoxyProperties.colocatingOnePgBranch() && primaryColocatedPartition(partitionId)) {
                    jdbcOrderStatus.run(request.input());
                    result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                } else {
                    var req = txnContext.wrap(request.input());
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                    Objects.requireNonNull(result, "TPC-C epoxy order-status response body unavailable");
                }

                done = true;
                return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    public EpoxyTxnCallbackV2 genDeliveryV2(TpccWorkRequest<Delivery.Input> request) {
        int warehouseId = request.input().warehouseId();
        int numPartitions = request.numPartitions();
        int pgPercentage = request.pgPercentage();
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
                String url = callPg ? "/tpcc/epoxy/pg/delivery/initial" : "/tpcc/epoxy/mysql/delivery/initial";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                if (callPg && epoxyProperties.colocatingOnePgBranch() && primaryColocatedPartition(partitionId)) {
                    jdbcDelivery.run(request.input());
                    result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                } else {
                    var req = txnContext.wrap(request.input());
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                    Objects.requireNonNull(result, "TPC-C epoxy delivery response body unavailable");
                }

                done = true;
                return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

    public EpoxyTxnCallbackV2 genStockLevelV2(TpccWorkRequest<StockLevel.Input> request) {
        int warehouseId = request.input().warehouseId();
        int numPartitions = request.numPartitions();
        int pgPercentage = request.pgPercentage();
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
                String url = callPg ? "/tpcc/epoxy/pg/stock-level/initial" : "/tpcc/epoxy/mysql/stock-level/initial";
                RestClient client = callPg ? pgRestClient : mysqlRestClient;

                WithBranchResult<Void> result;
                if (callPg && epoxyProperties.colocatingOnePgBranch() && primaryColocatedPartition(partitionId)) {
                    jdbcStockLevel.run(request.input());
                    result = WithBranchResult.BranchResult.EMPTY_SUCCESS.wrap(null);
                } else {
                    var req = txnContext.wrap(request.input());
                    result = client.post().uri(url).body(req).retrieve().body(WithBranchResult.VOID_TYPE_REF);
                    Objects.requireNonNull(result, "TPC-C epoxy stock-level response body unavailable");
                }

                done = true;
                return result.branchResult().wrap(callPg ? DbType.PG : DbType.MySQL);
            }
        };
    }

}
