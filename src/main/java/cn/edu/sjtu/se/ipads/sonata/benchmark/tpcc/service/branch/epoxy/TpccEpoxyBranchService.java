package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Dumper;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.bulk.Restorer;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.Payment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.epoxy.*;
import cn.edu.sjtu.se.ipads.sonata.exception.UserAbortException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.io.IOException;
import java.util.List;

@Slf4j
public class TpccEpoxyBranchService extends OutboundService {

    protected final PlatformTransactionManager transactionManager;

    protected final EpoxyNewOrder newOrder;
    protected final EpoxyPayment payment;
    private final Loader loader;
    private final Dumper dumper;
    private final Restorer restorer;
    private final JdbcClient jdbcClient;
    private final EpoxyOrderStatus orderStatus;
    private final EpoxyDelivery delivery;
    private final EpoxyStockLevel stockLevel;

    public TpccEpoxyBranchService(PlatformTransactionManager transactionManager, Loader loader, Dumper dumper,
            Restorer restorer, DataSource dataSource, Tables tables, DbType dbType) {
        this.transactionManager = transactionManager;
        this.loader = loader;
        this.dumper = dumper;
        this.restorer = restorer;

        this.jdbcClient = JdbcClient.create(dataSource);

        this.newOrder = new EpoxyNewOrder(tables, dataSource, dbType);
        this.payment = new EpoxyPayment(tables, dataSource, dbType);
        this.orderStatus = new EpoxyOrderStatus(tables, dataSource, dbType);
        this.delivery = new EpoxyDelivery(tables, dataSource, dbType);
        this.stockLevel = new EpoxyStockLevel(tables, dataSource, dbType);
    }

    public void init(int whCount, boolean clearHistories) throws Exception {
        loader.init(whCount, clearHistories);
    }

    public void restore(int whCount) throws IOException, InterruptedException {
        restorer.restore(whCount);
    }

    public void resetAndDump(int warehouses) throws Exception {
        loader.dropTables(warehouses);
        loader.init(warehouses, false);
        dumper.dump(warehouses);
    }

    public void dump(int warehouses) throws Exception {
        dumper.dump(warehouses);
    }

    public void dropTables(int warehouses) {
        loader.dropTables(warehouses);
    }

    public WithBranchResult<NewOrder.PrologueResult> newOrderPrologue(
            WithTxnContext<NewOrder.Context> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            var context = req.wrapped();
            NewOrder.PrologueResult result;
            try {
                result = newOrder.prologue(secondaryTxnContext, context);
            } catch (ItemNotFoundException e) {
                throw new UserAbortException("Abort due to invalid TPC-C item ID", e);
            }

            if (context.partitionRemoteItems().isEmpty()) {
                newOrder.epilogue(secondaryTxnContext, context, result.partitionLocalOrderLines());
                return null;  // reduce unnecessary serialization
            }
            return result;
        });
    }

    public WithBranchResult<List<OrderLine>> newOrderRemote(
            WithTxnContext<NewOrder.PartitionWork> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            int orderWarehouseId = req.wrapped().orderWarehouseId();
            int orderDistrictId = req.wrapped().orderDistrictId();
            int orderId = req.wrapped().orderId();
            var items = req.wrapped().warehouseItems();

            try {
                return newOrder.handlePartitionItems(secondaryTxnContext, orderWarehouseId, orderDistrictId, orderId,
                        items);
            } catch (ItemNotFoundException e) {
                throw new UserAbortException("Abort due to invalid TPC-C item ID", e);
            }
        });
    }

    public WithBranchResult<Void> newOrderEpilogue(WithTxnContext<NewOrderEndRequest> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            newOrder.epilogue(secondaryTxnContext, req.wrapped().context(), req.wrapped().orderLines);
            return null;
        });
    }

    public WithBranchResult<Payment.Context> paymentPrologue(WithTxnContext<Payment.Context> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            var context = req.wrapped();
            context = payment.prologue(secondaryTxnContext, context);
            if (context.isPartitionLocalCustomer()) {
                context = payment.handleCustomer(secondaryTxnContext, context);
                payment.epilogue(secondaryTxnContext, context);
                return null;  // reduce unnecessary serialization
            }

            return context;
        });
    }

    public WithBranchResult<Payment.Context> paymentRemote(WithTxnContext<Payment.Context> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> payment.handleCustomer(secondaryTxnContext, req.wrapped()));
    }

    public WithBranchResult<Void> paymentEpilogue(WithTxnContext<Payment.Context> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            payment.epilogue(secondaryTxnContext, req.wrapped());
            return null;
        });
    }

    public WithBranchResult<Void> orderStatus(WithTxnContext<Integer> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            orderStatus.run(secondaryTxnContext, req.wrapped());
            return null;
        });
    }

    public WithBranchResult<Void> delivery(WithTxnContext<Integer> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            delivery.run(secondaryTxnContext, req.wrapped());
            return null;
        });
    }

    public WithBranchResult<Void> stockLevel(WithTxnContext<Setup.Worker> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            stockLevel.run(secondaryTxnContext, req.wrapped());
            return null;
        });
    }

    public record NewOrderEndRequest(NewOrder.Context context, List<OrderLine> orderLines) {
    }

}
