package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.scalar;

import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithOkIndicator;
import cn.edu.sjtu.se.ipads.sonata.baselines.scalar.WithTxnId;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Dumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Restorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.ScalarLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Payment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.scalar.*;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.exception.transaction.TransactionException;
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
    private final ScalarPayment payment;
    private final ScalarOrderStatus orderStatus;
    private final ScalarDelivery delivery;
    private final ScalarStockLevel stockLevel;


    public TpccScalarBranchService(Dumper dumper, Restorer restorer, DistributedTransactionManager manager,
            Properties dbProps, Path tpccSchemaPath, DistributedTransactionManager transactionManager,
            TwoPhaseCommitTransactionManager twoPhaseCommitTransactionManager) {
        this.dumper = dumper;
        this.restorer = restorer;
        loader = new ScalarLoader(manager, dbProps, tpccSchemaPath);

        newOrder = new ScalarNewOrder(transactionManager, twoPhaseCommitTransactionManager);
        payment = new ScalarPayment(transactionManager, twoPhaseCommitTransactionManager);
        orderStatus = new ScalarOrderStatus(transactionManager, twoPhaseCommitTransactionManager);
        delivery = new ScalarDelivery(transactionManager, twoPhaseCommitTransactionManager);
        stockLevel = new ScalarStockLevel(transactionManager, twoPhaseCommitTransactionManager);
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

    public WithOkIndicator<NewOrder.PrologueResult> newOrderPrologue(WithTxnId<NewOrder.Context> req) {
        var context = req.wrapped();
        NewOrder.PrologueResult result;
        try {
            result = newOrder.prologue(req.txnId(), context);
        } catch (ItemNotFoundException | TransactionException e) {
            return WithOkIndicator.fail();
        }

        if (context.partitionRemoteItems().isEmpty()) {
            try {
                newOrder.epilogue(req.txnId(), context, result.partitionLocalOrderLines());
            } catch (TransactionException e) {
                return WithOkIndicator.fail();
            }
            return WithOkIndicator.okWith(null);  // reduce unnecessary serialization
        }

        return WithOkIndicator.okWith(result);
    }

    public WithOkIndicator<List<OrderLine>> newOrderRemote(WithTxnId<NewOrder.PartitionWork> req) {
        int orderWarehouseId = req.wrapped().orderWarehouseId();
        int orderDistrictId = req.wrapped().orderDistrictId();
        int orderId = req.wrapped().orderId();
        var items = req.wrapped().warehouseItems();

        try {
            return WithOkIndicator.okWith(
                    newOrder.handlePartitionItems(req.txnId(), orderWarehouseId, orderDistrictId, orderId, items));
        } catch (ItemNotFoundException | TransactionException e) {
            return WithOkIndicator.fail();
        }
    }

    public WithOkIndicator<Void> newOrderEpilogue(WithTxnId<NewOrder.NewOrderEndRequest> req) {
        try {
            newOrder.epilogue(req.txnId(), req.wrapped().context(), req.wrapped().orderLines());
        } catch (TransactionException e) {
            return WithOkIndicator.fail();
        }
        return WithOkIndicator.okWith(null);
    }

    public WithOkIndicator<Payment.Context> paymentPrologue(WithTxnId<Payment.Context> req) {
        var context = req.wrapped();
        try {
            context = payment.prologue(req.txnId(), context);
            if (context.isPartitionLocalCustomer()) {
                context = payment.handleCustomer(req.txnId(), context);
                payment.epilogue(req.txnId(), context);
                return WithOkIndicator.okWith(null);  // reduce unnecessary serialization
            }
        } catch (TransactionException e) {
            return WithOkIndicator.fail();
        }

        return WithOkIndicator.okWith(context);
    }

    public WithOkIndicator<Payment.Context> paymentRemote(WithTxnId<Payment.Context> req) {
        try {
            return WithOkIndicator.okWith(payment.handleCustomer(req.txnId(), req.wrapped()));
        } catch (TransactionException e) {
            return WithOkIndicator.fail();
        }
    }

    public WithOkIndicator<Void> paymentEpilogue(WithTxnId<Payment.Context> req) {
        try {
            payment.epilogue(req.txnId(), req.wrapped());
            return WithOkIndicator.okWith(null);
        } catch (TransactionException e) {
            return WithOkIndicator.fail();
        }
    }

    public boolean orderStatus(int req) {
        try {
            orderStatus.run(req);
            return true;
        } catch (TransactionException e) {
            return false;
        }
    }

    public boolean delivery(int req) {
        try {
            delivery.run(req);
            return true;
        } catch (TransactionException e) {
            return false;
        }
    }

    public boolean stockLevel(Setup.Worker req) {
        try {
            stockLevel.run(req);
            return true;
        } catch (TransactionException e) {
            return false;
        }
    }

}
