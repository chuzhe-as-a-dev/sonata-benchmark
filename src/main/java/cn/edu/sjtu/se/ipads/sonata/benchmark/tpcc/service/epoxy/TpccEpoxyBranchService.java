package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.exception.ItemNotFoundException;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.epoxy.*;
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

    public record NewOrderEndRequest(NewOrder.Context context, List<OrderLine> remoteOrderLines) {
    }

    private final Loader loader;
    private final JdbcClient jdbcClient;
    protected final NewOrder newOrder;
//    protected final Payment payment;
//    protected final Delivery delivery;
//    protected final OrderStatus orderStatus;
//    protected final StockLevel stockLevel;

    public TpccEpoxyBranchService(Loader loader, DataSource dataSource, Tables tables, DbType dbType) {
        this.loader = loader;
        this.jdbcClient = JdbcClient.create(dataSource);
        this.newOrder = new NewOrder(tables, dataSource, dbType);
//        this.payment = new Payment(tables, dataSource);
//        this.delivery = new Delivery(tables, dataSource);
//        this.orderStatus = new OrderStatus(tables, dataSource);
//        this.stockLevel = new StockLevel(tables, dataSource);
    }

    public void init(int whCount, boolean clearHistories, boolean clearTables) {
        if (clearTables) {
            loader.clearTables(whCount);
        }
        loader.init(whCount, clearHistories);
    }

    public WithBranchResult<Integer> newOrderPrologue(WithTxnContext<NewOrder.Context> req) throws Exception {
        SecondaryTxnContext secondaryTxnContext = new SecondaryTxnContext(jdbcClient, req.txnContext());
        return secondaryTxnContext.doBranch(() -> {
            var noContext = req.wrapped();
            int orderId;
            try {
                orderId = newOrder.prologue(secondaryTxnContext, noContext);
            } catch (ItemNotFoundException e) {
                throw new UserAbortException("Abort due to invalid TPC-C item ID", e);
            }

            if (noContext.remoteItems.isEmpty()) {
                newOrder.epilogue(secondaryTxnContext, noContext, Collections.emptyList());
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

}
