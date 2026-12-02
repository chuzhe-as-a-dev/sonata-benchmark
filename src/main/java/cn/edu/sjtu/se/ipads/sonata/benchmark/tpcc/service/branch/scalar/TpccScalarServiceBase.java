package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar;

import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.ScalarTxnTemplate;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithTxnId;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbCommitFailureException;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbUserAbortException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptResult;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.TpccWorkRequest;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Delivery;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Payment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.StockLevel;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.scalar.*;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.atPg;
import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.getPartitionId;

public abstract class TpccScalarServiceBase extends OutboundService {

    private final ScalarNewOrder newOrder;
    private final ScalarPayment payment;
    private final ScalarOrderStatus orderStatus;
    private final ScalarDelivery delivery;
    private final ScalarStockLevel stockLevel;
    private final ScalarTxnTemplate scalarTxnTemplate;


    public TpccScalarServiceBase(TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager,
            DistributedTransactionManager distributedTransactionManager, ScalarTxnTemplate scalarTxnTemplate) {
        newOrder = new ScalarNewOrder(twoPhaseCommitTransactionManager, distributedTransactionManager);
        payment = new ScalarPayment(twoPhaseCommitTransactionManager, distributedTransactionManager);
        orderStatus = new ScalarOrderStatus(twoPhaseCommitTransactionManager, distributedTransactionManager);
        delivery = new ScalarDelivery(twoPhaseCommitTransactionManager, distributedTransactionManager);
        stockLevel = new ScalarStockLevel(twoPhaseCommitTransactionManager, distributedTransactionManager);
        this.scalarTxnTemplate = scalarTxnTemplate;
    }

    public void doNewOrder(TpccWorkRequest<NewOrder.Input> request)
            throws TransactionException, ScalarDbCommitFailureException {
        scalarTxnTemplate.execute(genNewOrder(request));
    }

    public void doPayment(TpccWorkRequest<Payment.Input> request)
            throws TransactionException, ScalarDbCommitFailureException {
        scalarTxnTemplate.execute(genPayment(request));
    }

    public void doOrderStatus(TpccWorkRequest<OrderStatus.Input> request) throws TransactionException {
        if (!orderStatus(request.input())) {
            throw new GlobalTransactionRollbackException("TPC-C scalar failed to perform order status");
        }
    }

    public void doDelivery(TpccWorkRequest<Delivery.Input> request) throws TransactionException {
        if (!delivery(request.input())) {
            throw new GlobalTransactionRollbackException("TPC-C scalar failed to perform delivery");
        }
    }

    public void doStockLevel(TpccWorkRequest<StockLevel.Input> request) throws TransactionException {
        if (!stockLevel(request.input())) {
            throw new GlobalTransactionRollbackException("TPC-C scalar failed to perform stock level");
        }
    }

    private ScalarTxnTemplate.Callback genNewOrder(TpccWorkRequest<NewOrder.Input> request) {
        int warehouseId = request.input().warehouseId();
        int numPartitions = request.numPartitions();
        int pgPercentage = request.pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new ScalarTxnTemplate.Callback() {
            final NewOrder.Input input = request.input();
            final NewOrder.PrologueInput prologueInput = NewOrder.makePrologueInput(input);
            final List<OrderLine> orderLines = new ArrayList<>();
            Stage nextStage = Stage.PROLOGUE;
            List<NewOrder.PartitionItemsWork> partitionItemsWorks;
            int nextPartitionItemsWork = 0;

            @Override
            public boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            public DbType nextDb() {
                int nextPartitionId = switch (nextStage) {
                    case PROLOGUE, EPILOGUE -> partitionId;
                    case REMOTE_ITEMS -> partitionItemsWorks.get(nextPartitionItemsWork).partitionId();
                    case DONE -> throw new IllegalStateException("No database for completed transaction");
                };
                return atPg(nextPartitionId, numPartitions, pgPercentage) ? DbType.PG : DbType.MySQL;
            }

            @Override
            public void doNext(String txnId) throws ScalarDbUserAbortException {
                switch (nextStage) {
                    case PROLOGUE -> {
                        NewOrder.PrologueResult result;
                        try {
                            result = newOrder.prologue(txnId, prologueInput);
                        } catch (ItemNotFoundException e) {
                            throw new ScalarDbUserAbortException(AttemptOutcome.EXPECTED_FAILURE,
                                    "TPC-C New-Order contains an invalid item");
                        } catch (TransactionException e) {
                            throw new ScalarDbUserAbortException("TPC-C failed to perform new order prologue");
                        }

                        orderLines.addAll(result.partitionLocalOrderLines());
                        if (!prologueInput.hasPartitionRemoteItems()) {
                            nextStage = Stage.EPILOGUE;
                        } else {
                            // With order ID, we can now prepare remote works.
                            var orderId = result.orderId();
                            partitionItemsWorks = NewOrder.makePartitionItemsWork(input, orderId);

                            nextStage = Stage.REMOTE_ITEMS;
                        }
                    }
                    case REMOTE_ITEMS -> {
                        NewOrder.PartitionItemsWork work = partitionItemsWorks.get(nextPartitionItemsWork);
                        NewOrder.PartitionItemsInput partitionItemsInput = work.input();
                        boolean callPg = atPg(work.partitionId(), numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/scalar/pg/new-order/remote" : "/tpcc/scalar/mysql/new-order/remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        AttemptResult<NewOrder.PartitionItemsResult> result;
                        var req = new WithTxnId<>(partitionItemsInput, txnId);
                        var typeRef =
                                new ParameterizedTypeReference<AttemptResult<NewOrder.PartitionItemsResult>>() {
                        };
                        result = client.post().uri(url).body(req).retrieve().body(typeRef);
                        Objects.requireNonNull(result, "TPC-C scalar new-order-remote response body unavailable");
                        if (result.outcome() != AttemptOutcome.SUCCESS) {
                            throw new ScalarDbUserAbortException(result.outcome(),
                                    "TPC-C failed to perform new order remote");
                        }

                        orderLines.addAll(result.value().orderLines());
                        nextPartitionItemsWork++;
                        if (nextPartitionItemsWork == partitionItemsWorks.size()) {
                            nextStage = Stage.EPILOGUE;
                        }
                    }
                    case EPILOGUE -> {
                        try {
                            newOrder.epilogue(txnId, new NewOrder.EpilogueInput(input.warehouseId(), orderLines));
                        } catch (TransactionException e) {
                            throw new ScalarDbUserAbortException("TPC-C failed to perform new order epilogue");
                        }

                        nextStage = Stage.DONE;
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }

            enum Stage {PROLOGUE, REMOTE_ITEMS, EPILOGUE, DONE}
        };
    }

    private ScalarTxnTemplate.Callback genPayment(TpccWorkRequest<Payment.Input> request) {
        int warehouseId = request.input().warehouseId();
        int numPartitions = request.numPartitions();
        int pgPercentage = request.pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new ScalarTxnTemplate.Callback() {
            final Payment.PrologueInput input = Payment.makePrologueInput(request.input(), numPartitions);
            Payment.PrologueResult prologueResult;
            Payment.CustomerHandlingResult customerHandlingResult;
            Stage nextStage = Stage.PROLOGUE;

            @Override
            public boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            public DbType nextDb() {
                int nextPartitionId = switch (nextStage) {
                    case PROLOGUE, EPILOGUE -> partitionId;
                    case REMOTE_CUSTOMER -> input.customerPartitionId();
                    case DONE -> throw new IllegalStateException("No database for completed transaction");
                };
                return atPg(nextPartitionId, numPartitions, pgPercentage) ? DbType.PG : DbType.MySQL;
            }

            @Override
            public void doNext(String txnId) throws ScalarDbUserAbortException {
                switch (nextStage) {
                    case PROLOGUE -> {
                        try {
                            prologueResult = payment.prologue(txnId, input);
                        } catch (TransactionException e) {
                            throw new ScalarDbUserAbortException("TPC-C failed to perform payment prologue");
                        }

                        if (input.partitionLocalCustomer()) {
                            customerHandlingResult = prologueResult.partitionLocalCustomerResult();
                            nextStage = Stage.EPILOGUE;
                        } else {
                            nextStage = Stage.REMOTE_CUSTOMER;
                        }
                    }
                    case REMOTE_CUSTOMER -> {
                        boolean callPg = atPg(input.customerPartitionId(), numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/scalar/pg/payment/remote" : "/tpcc/scalar/mysql/payment/remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        AttemptResult<Payment.CustomerHandlingResult> result;
                        var req = new WithTxnId<>(Payment.makeCustomerHandlingInput(input), txnId);
                        var typeRef =
                                new ParameterizedTypeReference<AttemptResult<Payment.CustomerHandlingResult>>() {
                        };
                        result = client.post().uri(url).body(req).retrieve().body(typeRef);
                        Objects.requireNonNull(result, "TPC-C scalar payment-remote response body unavailable");
                        if (result.outcome() != AttemptOutcome.SUCCESS) {
                            throw new ScalarDbUserAbortException(result.outcome(),
                                    "TPC-C failed to perform payment remote");
                        }

                        customerHandlingResult = result.value();
                        nextStage = Stage.EPILOGUE;
                    }
                    case EPILOGUE -> {
                        try {
                            payment.epilogue(txnId,
                                    Payment.makeEpilogueInput(input, prologueResult, customerHandlingResult));
                        } catch (TransactionException e) {
                            throw new ScalarDbUserAbortException("TPC-C failed to perform payment epilogue");
                        }

                        nextStage = Stage.DONE;
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }

            enum Stage {PROLOGUE, REMOTE_CUSTOMER, EPILOGUE, DONE}
        };
    }

    public AttemptResult<NewOrder.PartitionItemsResult> newOrderRemote(
            WithTxnId<NewOrder.PartitionItemsInput> req) {
        int orderWarehouseId = req.wrapped().orderWarehouseId();
        int orderDistrictId = req.wrapped().orderDistrictId();
        int orderId = req.wrapped().orderId();
        try {
            return new AttemptResult<>(AttemptOutcome.SUCCESS, new NewOrder.PartitionItemsResult(
                    newOrder.handlePartitionItems(req.txnId(), orderWarehouseId, orderDistrictId, orderId,
                            req.wrapped().warehouseItems())));
        } catch (ItemNotFoundException e) {
            return new AttemptResult<>(AttemptOutcome.EXPECTED_FAILURE, null);
        } catch (TransactionException e) {
            return new AttemptResult<>(AttemptOutcome.RETRYABLE_FAILURE, null);
        }
    }

    public AttemptResult<Payment.CustomerHandlingResult> paymentRemote(
            WithTxnId<Payment.CustomerHandlingInput> req) {
        try {
            return new AttemptResult<>(AttemptOutcome.SUCCESS,
                    payment.handleCustomer(req.txnId(), req.wrapped()));
        } catch (TransactionException e) {
            return new AttemptResult<>(AttemptOutcome.RETRYABLE_FAILURE, null);
        }
    }

    public boolean orderStatus(OrderStatus.Input req) throws TransactionException {
        return orderStatus.run(req);
    }

    public boolean delivery(Delivery.Input req) throws TransactionException {
        return delivery.run(req);
    }

    public boolean stockLevel(StockLevel.Input req) throws TransactionException {
        return stockLevel.run(req);
    }

}
