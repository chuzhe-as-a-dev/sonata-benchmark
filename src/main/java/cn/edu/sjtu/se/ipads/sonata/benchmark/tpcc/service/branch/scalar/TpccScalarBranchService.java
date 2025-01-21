package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar;

import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithOkIndicator;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithTxnId;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Dumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Restorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.ScalarLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.scalar.ScalarNewOrder;
import cn.edu.sjtu.se.ipads.sonata.exception.UserAbortException;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.CrudException;
import com.scalar.db.exception.transaction.TransactionException;
import com.scalar.db.exception.transaction.TransactionNotFoundException;
import com.scalar.db.schemaloader.SchemaLoaderException;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

public class TpccScalarBranchService extends OutboundService {

    private final Dumper dumper;
    private final Restorer restorer;
    private final ScalarLoader loader;

    private final ScalarNewOrder newOrder;

    public TpccScalarBranchService(Dumper dumper, Restorer restorer, DistributedTransactionManager manager,
            Properties dbProps, Path tpccSchemaPath, DbType dbType,
            TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager) {
        this.dumper = dumper;
        this.restorer = restorer;
        loader = new ScalarLoader(manager, dbProps, tpccSchemaPath);

        newOrder = new ScalarNewOrder(dbType, twoPhaseCommitTransactionManager);
    }

    public void init(int whCount, boolean skipItemLoad, int concurrency) throws SchemaLoaderException {
        loader.init(whCount, skipItemLoad, concurrency);
    }

    public void restore(int whCount) throws IOException, InterruptedException {
        restorer.restore(whCount);
    }

    public void resetAndDump(int warehouses, boolean skipItemLoad, int concurrency) throws Exception {
        loader.clearTables();
        loader.init(warehouses, skipItemLoad, concurrency);
        dumper.dump(warehouses);
    }

    public void dump(int warehouses) throws Exception {
        dumper.dump(warehouses);
    }

    public void clearTables() throws SchemaLoaderException {
        loader.clearTables();
    }

    public WithOkIndicator<NewOrder.PrologueResult> newOrderPrologue(
            WithTxnId<NewOrder.Context> req) throws TransactionException {
        var context = req.wrapped();
        NewOrder.PrologueResult result;
        try {
            result = newOrder.prologue(req.txnId(), context);
        } catch (ItemNotFoundException e) {
            throw new UserAbortException("Abort due to invalid TPC-C item ID", e);
        }

        if (context.partitionRemoteItems().isEmpty()) {
            newOrder.epilogue(req.txnId(), context, result.partitionLocalOrderLines());
            return null;  // reduce unnecessary serialization
        }

        return new WithOkIndicator<>(result, true);
    }

    public WithOkIndicator<List<OrderLine>> newOrderRemote(
            WithTxnId<NewOrder.PartitionWork> req) throws TransactionException {
        int orderWarehouseId = req.wrapped().orderWarehouseId();
        int orderDistrictId = req.wrapped().orderDistrictId();
        int orderId = req.wrapped().orderId();
        var items = req.wrapped().warehouseItems();

        try {
            return new WithOkIndicator<>(
                    newOrder.handlePartitionItems(req.txnId(), orderWarehouseId, orderDistrictId, orderId, items),
                    true);
        } catch (ItemNotFoundException e) {
            throw new UserAbortException("Abort due to invalid TPC-C item ID", e);
        }
    }

    public WithOkIndicator<Void> newOrderEpilogue(
            WithTxnId<NewOrder.NewOrderEndRequest> req) throws TransactionNotFoundException, CrudException {
        newOrder.epilogue(req.txnId(), req.wrapped().context(), req.wrapped().orderLines());
        return new WithOkIndicator<>(null, true);
    }

}
