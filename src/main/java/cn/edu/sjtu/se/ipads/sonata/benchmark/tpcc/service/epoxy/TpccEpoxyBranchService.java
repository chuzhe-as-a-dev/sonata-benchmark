package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy.EpoxyNewOrder;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy.EpoxyPayment;
import cn.edu.sjtu.se.ipads.sonata.epoxy.SecondaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.BranchResult;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithBranchResult;
import cn.edu.sjtu.se.ipads.sonata.epoxy.dto.WithTxnContext;
import cn.edu.sjtu.se.ipads.sonata.exception.UserAbortException;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.util.Collections;
import java.util.List;

@Slf4j
public class TpccEpoxyBranchService extends OutboundService {

    public record NewOrderEndRequest(EpoxyNewOrder.Context context, List<OrderLine> remoteOrderLines) {
    }

    private final Loader loader;
    private final JdbcClient jdbcClient;
    protected final EpoxyNewOrder newOrder;
    protected final EpoxyPayment payment;

    public TpccEpoxyBranchService(Loader loader, DataSource dataSource, Tables tables, DbType dbType) {
        this.loader = loader;
        this.jdbcClient = JdbcClient.create(dataSource);
        this.newOrder = new EpoxyNewOrder(tables, dataSource, dbType);
        this.payment = new EpoxyPayment(tables, dataSource, dbType);
    }

    public void init(int whCount, boolean clearHistories, boolean clearTables) {
        if (clearTables) {
            loader.clearTables(whCount);
        }
        loader.init(whCount, clearHistories);
    }

    public WithBranchResult<Integer> newOrderPrologue(WithTxnContext<EpoxyNewOrder.Context> req) throws Exception {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext());
        return secondaryTxnContext.doBranch(() -> {
            var context = req.wrapped();
            int orderId;
            try {
                orderId = newOrder.prologue(secondaryTxnContext, context);
            } catch (ItemNotFoundException e) {
                throw new UserAbortException("Abort due to invalid TPC-C item ID", e);
            }

            if (context.remoteItems.isEmpty()) {
                newOrder.epilogue(secondaryTxnContext, context, Collections.emptyList());
            }
            return orderId;
        });
    }

    public WithBranchResult<List<OrderLine>> newOrderRemote(
            WithTxnContext<cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder.RemoteWork> req) throws Exception {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext());
        return secondaryTxnContext.doBranch(() -> {
            try {
                return newOrder.handleRemoteItems(secondaryTxnContext, req.wrapped());
            } catch (ItemNotFoundException e) {
                throw new UserAbortException("Abort due to invalid TPC-C item ID", e);
            }
        });
    }

    public BranchResult newOrderEpilogue(WithTxnContext<NewOrderEndRequest> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext());
        return secondaryTxnContext.doBranch(
                () -> newOrder.epilogue(secondaryTxnContext, req.wrapped().context(), req.wrapped().remoteOrderLines));
    }

    public WithBranchResult<EpoxyPayment.Context> paymentPrologue(
            WithTxnContext<EpoxyPayment.Context> req) throws Exception {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext());
        return secondaryTxnContext.doBranch(() -> {
            var context = req.wrapped();
            context = payment.prologue(secondaryTxnContext, context);
            if (context.isLocalCustomer()) {
                context = payment.handleCustomer(secondaryTxnContext, context);
                payment.epilogue(secondaryTxnContext, context);
            }

            return context;
        });
    }

    public WithBranchResult<EpoxyPayment.Context> paymentRemote(
            WithTxnContext<EpoxyPayment.Context> req) throws Exception {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext());
        return secondaryTxnContext.doBranch(() -> payment.handleCustomer(secondaryTxnContext, req.wrapped()));
    }

    public BranchResult paymentEpilogue(WithTxnContext<EpoxyPayment.Context> req) {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext());
        return secondaryTxnContext.doBranch(() -> payment.epilogue(secondaryTxnContext, req.wrapped()));
    }

}
