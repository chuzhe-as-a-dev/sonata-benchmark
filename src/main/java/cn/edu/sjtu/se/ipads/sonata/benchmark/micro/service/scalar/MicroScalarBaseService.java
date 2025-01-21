package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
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

}
