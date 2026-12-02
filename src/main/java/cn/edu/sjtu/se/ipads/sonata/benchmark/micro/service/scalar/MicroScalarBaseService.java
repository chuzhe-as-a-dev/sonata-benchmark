package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.ScalarTxnTemplate;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithTxnId;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbCommitFailureException;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.exception.ScalarDbUserAbortException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.micro.dto.MicroWorkRequest;
import com.scalar.db.api.*;
import com.scalar.db.exception.storage.ExecutionException;
import com.scalar.db.exception.transaction.TransactionException;
import com.scalar.db.io.DataType;
import com.scalar.db.io.Key;
import com.scalar.db.schemaloader.SchemaLoaderException;
import com.scalar.db.service.TransactionFactory;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.Objects;
import org.springframework.web.client.RestClient;

public class MicroScalarBaseService extends OutboundService {

    protected final TransactionFactory factory;
    protected final TwoPhaseCommitTransactionManager manager;

    public MicroScalarBaseService(TransactionFactory factory, TwoPhaseCommitTransactionManager manager) {
        this.factory = factory;
        this.manager = manager;
    }

    public void init(int tables, int tableSize,
            boolean drop) throws IOException, SchemaLoaderException, TransactionException, ExecutionException {

        DistributedTransactionAdmin admin = factory.getTransactionAdmin();
        admin.createCoordinatorTables(true);
        admin.repairCoordinatorTables(Collections.emptyMap());
        admin.createNamespace("micro_scalar", true);
        for (int i = 0; i < tables; i++) {
            if (drop) {
                admin.dropTable("micro_scalar", "micro-" + i, true);
            }

            TableMetadata tableMetadata = TableMetadata.newBuilder()
                    .addColumn("key", DataType.INT)
                    .addColumn("value", DataType.INT)
                    .addPartitionKey("key")
                    .build();
            admin.createTable("micro_scalar", "micro-" + i, tableMetadata, true);
            admin.repairTable("micro_scalar", "micro-" + i, tableMetadata, Collections.emptyMap());
        }
        admin.close();

        DistributedTransactionManager manager = factory.getTransactionManager();
        for (int i = 0; i < tables; i++) {
            DistributedTransaction transaction = null;
            try {
                transaction = manager.start();
                for (int rowId = 0; rowId < tableSize; rowId++) {
                    var op = Upsert.newBuilder()
                            .namespace("micro_scalar")
                            .table("micro-" + i)
                            .partitionKey(Key.ofInt("key", rowId))
                            .intValue("value", 0)
                            .build();
                    transaction.upsert(op);
                }
                transaction.commit();
            } catch (Exception e) {
                if (transaction != null) {
                    transaction.abort();
                }
                throw e;
            }
        }
        manager.close();

    }

    public void doBranch(int tableId, List<Integer> readSet, List<Integer> writeSet,
            String txnId) throws TransactionException {
        TwoPhaseCommitTransaction transaction = manager.join(txnId);

        // Do read first
        for (int key : readSet) {
            transaction.get(Get.newBuilder()
                    .namespace("micro_scalar")
                    .table("micro-" + tableId)
                    .partitionKey(Key.ofInt("key", key))
                    .build());
        }

        // Do write then
        for (int key : writeSet) {
            transaction.update(Update.newBuilder()
                    .namespace("micro_scalar")
                    .table("micro-" + tableId)
                    .partitionKey(Key.ofInt("key", key))
                    .intValue("value", ThreadLocalRandom.current().nextInt())
                    .build());
        }
    }

    protected void doWork(MicroWorkRequest request, ScalarTxnTemplate scalarTxnTemplate)
            throws TransactionException, ScalarDbCommitFailureException {
        scalarTxnTemplate.execute(new ScalarTxnTemplate.Callback() {
            private int nextBranch;

            @Override
            public boolean hasNext() {
                return nextBranch < request.branches().size();
            }

            @Override
            public DbType nextDb() {
                return request.branches().get(nextBranch).pg() ? DbType.PG : DbType.MySQL;
            }

            @Override
            public void doNext(String txnId) throws ScalarDbUserAbortException {
                MicroWorkRequest.TargetedBranch target = request.branches().get(nextBranch++);
                RestClient client = target.pg() ? pgRestClient : mysqlRestClient;
                String database = target.pg() ? "pg" : "mysql";
                Boolean ok = client.post()
                        .uri("/micro/scalar/%s/branches".formatted(database))
                        .body(new WithTxnId<>(target.branch(), txnId))
                        .retrieve()
                        .body(Boolean.class);
                Objects.requireNonNull(ok, "Micro Scalar branch response body unavailable");
                if (!ok) {
                    throw new ScalarDbUserAbortException("Micro");
                }
            }
        });
    }

}
