package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar;

import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.ScalarTxnTemplate;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithOkIndicator;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithTxnId;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbCommitFailureException;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbUserAbortException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgScalarDumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.PgScalarRestorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Payment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Transaction;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Properties;

import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.atPg;
import static cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines.getPartitionId;

@Service
public class TpccScalarPgService extends TpccScalarBranchService {

    private final ScalarTxnTemplate scalarTxnTemplate;

    public TpccScalarPgService(@Qualifier("pgScalarManager") DistributedTransactionManager manager,
            @Qualifier("pgScalarProps") Properties dbProps, Path tpccSchemaPath, ScalarTxnTemplate scalarTxnTemplate,
            @Qualifier("pgScalarManager") DistributedTransactionManager distributedTransactionManager,
            @Qualifier("pgScalar2pcManager") TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager,
            PgScalarDumper dumper, PgScalarRestorer restorer) {
        super(dumper, restorer, manager, dbProps, tpccSchemaPath, distributedTransactionManager,
                twoPhaseCommitTransactionManager);
        this.scalarTxnTemplate = scalarTxnTemplate;
    }

    public void doWork(Setup setup,
            Transaction.TxnType type) throws TransactionException, ScalarDbCommitFailureException {
        if (type == Transaction.TxnType.NO || type == Transaction.TxnType.PAY) {
            doDistributedWork(setup, type);
        } else {
            doLocalWork(setup, type);
        }
    }

    private void doDistributedWork(Setup setup,
            Transaction.TxnType type) throws TransactionException, ScalarDbCommitFailureException {
        switch (type) {
            case NO -> scalarTxnTemplate.execute(genNewOrder(setup));
            case PAY -> scalarTxnTemplate.execute(genPayment(setup));
            default -> throw new IllegalStateException("Unexpected value: " + type);
        }
    }

    private void doLocalWork(Setup setup, Transaction.TxnType type) {
        int warehouseId = setup.worker().warehouseId();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
        String url = callPg ? "/tpcc/scalar/pg" : "/tpcc/scalar/mysql";
        RestClient client = callPg ? pgRestClient : mysqlRestClient;
        Boolean result;
        switch (type) {
            case OS -> {
                url += "/order-status";
                result = client.post().uri(url).body(warehouseId).retrieve().body(Boolean.class);
            }
            case DEL -> {
                url += "/delivery";
                result = client.post().uri(url).body(warehouseId).retrieve().body(Boolean.class);
            }
            case SL -> {
                url += "/stock-level";
                result = client.post().uri(url).body(setup.worker()).retrieve().body(Boolean.class);
            }
            default -> throw new IllegalStateException("Unexpected value: " + type);
        }
        Objects.requireNonNull(result, "TPC-C scalar %s response body unavailable".formatted(type));
        if (!result) {
            throw new GlobalTransactionRollbackException("TPC-C scalar failed to perform %s".formatted(type));
        }

    }

    private ScalarTxnTemplate.Callback genNewOrder(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int remoteItemChance = setup.workload().remoteItemChance();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new ScalarTxnTemplate.Callback() {
            // Prepare input at PG, even if the home warehouse is at MySQL
            final NewOrder.Context context = NewOrder.makeContext(warehouseId, numWarehouses, numPartitions,
                    remoteItemChance);
            final List<OrderLine> orderLines = new ArrayList<>();
            Stage nextStage = Stage.PROLOGUE;
            List<NewOrder.PartitionWork> remotePartitionWorks;
            int nextPartitionWork = 0;

            @Override
            public boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            public DbType doNext(String txnId) throws ScalarDbUserAbortException {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/scalar/pg/new-order-prologue" : "/tpcc/scalar/mysql/new-order-prologue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithOkIndicator<NewOrder.PrologueResult> result;
                        var req = new WithTxnId<>(context, txnId);
                        var typeRef = new ParameterizedTypeReference<WithOkIndicator<NewOrder.PrologueResult>>() {
                        };
                        result = client.post().uri(url).body(req).retrieve().body(typeRef);
                        Objects.requireNonNull(result, "TPC-C scalar new-order-prologue response body unavailable");
                        if (!result.ok()) {
                            throw new ScalarDbUserAbortException("TPC-C failed to perform new order prologue");
                        }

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

                        return callPg ? DbType.PG : DbType.MySQL;
                    }
                    case REMOTE -> {
                        NewOrder.PartitionWork work = remotePartitionWorks.get(nextPartitionWork);
                        int remotePartitionId = work.partitionId();
                        boolean callPg = atPg(remotePartitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/scalar/pg/new-order-remote" : "/tpcc/scalar/mysql/new-order-remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithOkIndicator<List<OrderLine>> result;
                        var req = new WithTxnId<>(work, txnId);
                        var typeRef = new ParameterizedTypeReference<WithOkIndicator<List<OrderLine>>>() {
                        };
                        result = client.post().uri(url).body(req).retrieve().body(typeRef);
                        Objects.requireNonNull(result, "TPC-C scalar new-order-remote response body unavailable");
                        if (!result.ok()) {
                            throw new ScalarDbUserAbortException("TPC-C failed to perform new order remote");
                        }

                        orderLines.addAll(result.wrapped());
                        nextPartitionWork++;
                        if (nextPartitionWork == remotePartitionWorks.size()) {
                            nextStage = Stage.EPILOGUE;
                        }

                        return callPg ? DbType.PG : DbType.MySQL;
                    }
                    case EPILOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/scalar/pg/new-order-epilogue" : "/tpcc/scalar/mysql/new-order-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithOkIndicator<Void> result;
                        var req = new WithTxnId<>(new NewOrder.NewOrderEndRequest(context, orderLines), txnId);
                        result = client.post().uri(url).body(req).retrieve().body(WithOkIndicator.VOID_TYPE_REF);
                        Objects.requireNonNull(result, "TPC-C scalar new-order-epilogue response body unavailable");
                        if (!result.ok()) {
                            throw new ScalarDbUserAbortException("TPC-C failed to perform new order remote");
                        }

                        nextStage = Stage.DONE;
                        return callPg ? DbType.PG : DbType.MySQL;
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }

            enum Stage {PROLOGUE, REMOTE, EPILOGUE, DONE}
        };
    }

    private ScalarTxnTemplate.Callback genPayment(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int numPartitions = setup.workload().numPartitions();
        int pgPercentage = setup.workload().pgPercentage();
        int partitionId = getPartitionId(warehouseId, numPartitions);

        return new ScalarTxnTemplate.Callback() {
            Payment.Context context = Payment.makeContext(warehouseId, numWarehouses, numPartitions);
            Stage nextStage = Stage.PROLOGUE;

            @Override
            public boolean hasNext() {
                return nextStage != Stage.DONE;
            }

            @Override
            public DbType doNext(String txnId) throws ScalarDbUserAbortException {
                switch (nextStage) {
                    case PROLOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/scalar/pg/payment-prologue" : "/tpcc/scalar/mysql/payment-prologue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithOkIndicator<Payment.Context> result;
                        var req = new WithTxnId<>(context, txnId);
                        var typeRef = new ParameterizedTypeReference<WithOkIndicator<Payment.Context>>() {
                        };
                        result = client.post().uri(url).body(req).retrieve().body(typeRef);
                        Objects.requireNonNull(result, "TPC-C scalar payment-prologue response body unavailable");
                        if (!result.ok()) {
                            throw new ScalarDbUserAbortException("TPC-C failed to perform payment prologue");
                        }

                        if (context.isPartitionLocalCustomer()) {
                            // when local, handle customer & epilogue is included in the prologue call, so we are done
                            nextStage = Stage.DONE;
                        } else {
                            context = result.wrapped();  // assign after checking partition-locality!
                            nextStage = Stage.REMOTE;
                        }

                        return callPg ? DbType.PG : DbType.MySQL;
                    }
                    case REMOTE -> {
                        boolean callPg = atPg(context.customerPartitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/scalar/pg/payment-remote" : "/tpcc/scalar/mysql/payment-remote";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithOkIndicator<Payment.Context> result;
                        var req = new WithTxnId<>(context, txnId);
                        var typeRef = new ParameterizedTypeReference<WithOkIndicator<Payment.Context>>() {
                        };
                        result = client.post().uri(url).body(req).retrieve().body(typeRef);
                        Objects.requireNonNull(result, "TPC-C scalar payment-remote response body unavailable");
                        if (!result.ok()) {
                            throw new ScalarDbUserAbortException("TPC-C failed to perform payment remote");
                        }

                        context = result.wrapped();
                        nextStage = Stage.EPILOGUE;

                        return callPg ? DbType.PG : DbType.MySQL;
                    }
                    case EPILOGUE -> {
                        boolean callPg = atPg(partitionId, numPartitions, pgPercentage);
                        String url = callPg ? "/tpcc/scalar/pg/payment-epilogue" : "/tpcc/scalar/mysql/payment-epilogue";
                        RestClient client = callPg ? pgRestClient : mysqlRestClient;

                        WithOkIndicator<Void> result;
                        var req = new WithTxnId<>(context, txnId);
                        result = client.post().uri(url).body(req).retrieve().body(WithOkIndicator.VOID_TYPE_REF);
                        Objects.requireNonNull(result, "TPC-C scalar payment-epilogue response body unavailable");
                        if (!result.ok()) {
                            throw new ScalarDbUserAbortException("TPC-C failed to perform payment epilogue");
                        }

                        nextStage = Stage.DONE;
                        return callPg ? DbType.PG : DbType.MySQL;
                    }
                    default -> throw new IllegalStateException("Unexpected value: " + nextStage);
                }
            }

            enum Stage {PROLOGUE, REMOTE, EPILOGUE, DONE}
        };
    }

}
