package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service.scalar;

import com.scalar.db.api.*;
import com.scalar.db.exception.storage.ExecutionException;
import com.scalar.db.exception.transaction.TransactionException;
import com.scalar.db.io.DataType;
import com.scalar.db.io.Key;
import com.scalar.db.schemaloader.SchemaLoaderException;
import com.scalar.db.service.TransactionFactory;
import org.springframework.core.io.ResourceLoader;

import java.io.IOException;
import java.util.Properties;

public class MicroScalarBaseService {

    protected final TransactionFactory factory;
    protected final DistributedTransactionManager manager;

    private int numTable;


    public MicroScalarBaseService(ResourceLoader resourceLoader, String dbPropsFilename) throws IOException {

        Properties dbProps = new Properties();
        dbProps.load(resourceLoader.getResource("classpath:" + dbPropsFilename).getInputStream());
        factory = TransactionFactory.create(dbProps);
        manager = factory.getTransactionManager();

    }

    public void init(int tables, int tableSize,
            boolean drop) throws IOException, SchemaLoaderException, TransactionException, ExecutionException {

        numTable = tables;

        DistributedTransactionAdmin admin = factory.getTransactionAdmin();
        admin.createCoordinatorTables(true);
        admin.createNamespace("scalar", true);
        for (int i = 0; i < tables; i++) {
            if (drop) {
                admin.dropTable("scalar", "micro-" + i, true);
            }

            TableMetadata tableMetadata = TableMetadata.newBuilder()
                    .addColumn("key", DataType.INT)
                    .addColumn("value", DataType.INT)
                    .addPartitionKey("key")
                    .build();
            admin.createTable("scalar", "micro-" + i, tableMetadata, true);
        }
        admin.close();

        for (int i = 0; i < tables; i++) {
            DistributedTransaction transaction = null;
            try {
                transaction = manager.start();
                for (int rowId = 0; rowId < tableSize; rowId++) {
                    var op = Upsert.newBuilder()
                            .namespace("scalar")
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

    }
}
