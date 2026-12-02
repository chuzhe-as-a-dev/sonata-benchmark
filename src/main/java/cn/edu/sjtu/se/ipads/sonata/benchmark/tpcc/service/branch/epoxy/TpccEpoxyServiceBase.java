package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy;

import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.exception.EpoxyUserAbortException;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.table.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Delivery;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.OrderStatus;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.Payment;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.shared.StockLevel;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.epoxy.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

@Slf4j
public abstract class TpccEpoxyServiceBase extends OutboundService {

    protected final PlatformTransactionManager transactionManager;

    protected final EpoxyNewOrder newOrder;
    protected final EpoxyPayment payment;
    private final JdbcClient jdbcClient;
    private final EpoxyOrderStatus orderStatus;
    private final EpoxyDelivery delivery;
    private final EpoxyStockLevel stockLevel;

    public TpccEpoxyServiceBase(PlatformTransactionManager transactionManager, DataSource dataSource, Tables tables,
            DbType dbType) {
        this.transactionManager = transactionManager;
        this.jdbcClient = JdbcClient.create(dataSource);

        this.newOrder = new EpoxyNewOrder(tables, dataSource, dbType);
        this.payment = new EpoxyPayment(tables, dataSource, dbType);
        this.orderStatus = new EpoxyOrderStatus(tables, dataSource, dbType);
        this.delivery = new EpoxyDelivery(tables, dataSource, dbType);
        this.stockLevel = new EpoxyStockLevel(tables, dataSource, dbType);
    }

    public WithBranchResult<NewOrder.PrologueResult> newOrderHomeBranch(
            WithTxnContext<NewOrder.PrologueInput> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            NewOrder.PrologueInput input = req.wrapped();
            NewOrder.PrologueResult result;
            try {
                result = newOrder.prologue(secondaryTxnContext, input);
            } catch (ItemNotFoundException e) {
                throw new EpoxyUserAbortException(AttemptOutcome.EXPECTED_FAILURE,
                        "Abort due to invalid TPC-C item ID", e);
            }

            if (!input.hasPartitionRemoteItems()) {
                newOrder.epilogue(secondaryTxnContext,
                        new NewOrder.EpilogueInput(input.warehouseId(), result.partitionLocalOrderLines()));
                return null;
            }
            return result;
        });
    }

    public WithBranchResult<NewOrder.PartitionItemsResult> newOrderRemote(
            WithTxnContext<NewOrder.PartitionItemsInput> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            int orderWarehouseId = req.wrapped().orderWarehouseId();
            int orderDistrictId = req.wrapped().orderDistrictId();
            int orderId = req.wrapped().orderId();
            try {
                return new NewOrder.PartitionItemsResult(newOrder.handlePartitionItems(secondaryTxnContext,
                        orderWarehouseId, orderDistrictId, orderId, req.wrapped().warehouseItems()));
            } catch (ItemNotFoundException e) {
                throw new EpoxyUserAbortException(AttemptOutcome.EXPECTED_FAILURE,
                        "Abort due to invalid TPC-C item ID", e);
            }
        });
    }

    public WithBranchResult<Void> newOrderEpilogue(WithTxnContext<NewOrder.EpilogueInput> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            newOrder.epilogue(secondaryTxnContext, req.wrapped());
            return null;
        });
    }

    public WithBranchResult<Payment.PrologueResult> paymentHomeBranch(
            WithTxnContext<Payment.PrologueInput> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            Payment.PrologueInput input = req.wrapped();
            Payment.PrologueResult result = payment.prologue(secondaryTxnContext, input);
            if (input.partitionLocalCustomer()) {
                payment.epilogue(secondaryTxnContext,
                        Payment.makeEpilogueInput(input, result, result.partitionLocalCustomerResult()));
                return null;
            }
            return result;
        });
    }

    public WithBranchResult<Payment.CustomerHandlingResult> paymentRemote(
            WithTxnContext<Payment.CustomerHandlingInput> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> payment.handleCustomer(secondaryTxnContext, req.wrapped()));
    }

    public WithBranchResult<Void> paymentEpilogue(WithTxnContext<Payment.EpilogueInput> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            payment.epilogue(secondaryTxnContext, req.wrapped());
            return null;
        });
    }

    public WithBranchResult<Void> orderStatus(WithTxnContext<OrderStatus.Input> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            orderStatus.run(secondaryTxnContext, req.wrapped());
            return null;
        });
    }

    public WithBranchResult<Void> delivery(WithTxnContext<Delivery.Input> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            delivery.run(secondaryTxnContext, req.wrapped());
            return null;
        });
    }

    public WithBranchResult<Void> stockLevel(WithTxnContext<StockLevel.Input> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext(),
                transactionManager);
        return secondaryTxnContext.doBranch(() -> {
            stockLevel.run(secondaryTxnContext, req.wrapped());
            return null;
        });
    }

}
