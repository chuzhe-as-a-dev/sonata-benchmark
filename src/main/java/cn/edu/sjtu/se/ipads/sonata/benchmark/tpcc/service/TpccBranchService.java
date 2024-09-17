package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.txn.*;
import cn.edu.sjtu.se.ipads.sonata.ticket.Routine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
public class TpccBranchService extends OutboundService {
    public record WithTicket<T>(long ticket, T wrapped) {
    }

    private final Loader loader;
    private final NewOrder newOrder;
    private final Payment payment;
    private final Delivery delivery;
    private final OrderStatus orderStatus;
    private final StockLevel stockLevel;
    private final Routine ticketRoutine;

    public TpccBranchService(Loader loader, DataSource dataSource, Tables tables) {
        this.loader = loader;
        this.newOrder = new NewOrder(tables, dataSource);
        this.payment = new Payment(tables, dataSource);
        this.delivery = new Delivery(tables, dataSource);
        this.orderStatus = new OrderStatus(tables, dataSource);
        this.stockLevel = new StockLevel(tables, dataSource);
        this.ticketRoutine = new Routine(dataSource);
    }

    public void init(int whCount, boolean clearHistories) throws Exception {
        loader.init(whCount, clearHistories);
        ticketRoutine.reset();
    }

    public void doNewOrder(Setup setup, Long ts) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int pgPercentage = setup.workload().pgPercentage();
        int remoteItemChance = setup.workload().remoteItemChance();

        if (ts != null) {
            ticketRoutine.takeTicket(warehouseId, ts);
        }

        newOrder.run(warehouseId, numWarehouses, remoteItemChance, (NewOrder.RemoteWork work) -> {
            int remoteWarehouseId = work.supplierWarehouseId();
            boolean callPg = Routines.atPg(remoteWarehouseId, numWarehouses, pgPercentage);
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            String url = callPg ? "/tpcc/pg/new-order-remote" : "/tpcc/mysql/new-order-remote";
            if (ts != null) {
                url += "-ticket";
            }

            var typeRef = new ParameterizedTypeReference<Optional<List<OrderLine>>>() {
            };
            if (ts != null) {
                var body = new WithTicket<NewOrder.RemoteWork>(ts, work);
                var result = client.post().uri(url).body(body).retrieve().body(typeRef);
                Objects.requireNonNull(result, "TPC-C new-order-remote response body unavailable");
                return result;
            } else {
                var result = client.post().uri(url).body(work).retrieve().body(typeRef);
                Objects.requireNonNull(result, "TPC-C new-order-remote response body unavailable");
                return result;
            }

        });
    }

    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork work, Long ts) {
        if (ts != null) {
            ticketRoutine.takeTicket(work.supplierWarehouseId(), ts);
        }

        return newOrder.handleRemoteItems(work);
    }

    public void doPayment(Setup setup, Long ts) {
        int warehouseId = setup.worker().warehouseId();
        int numWarehouses = setup.workload().numWarehouses();
        int pgPercentage = setup.workload().pgPercentage();

        if (ts != null) {
            ticketRoutine.takeTicket(warehouseId, ts);
        }

        payment.run(warehouseId, numWarehouses, work -> {
            int remoteWarehouseId = work.customerWarehouseId();
            boolean callPg = Routines.atPg(remoteWarehouseId, numWarehouses, pgPercentage);
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            String url = callPg ? "/tpcc/pg/payment-remote" : "/tpcc/mysql/payment-remote";
            if (ts != null) {
                url += "-ticket";
            }

            var typeRef = new ParameterizedTypeReference<Optional<CustomerFinder.Customer>>() {
            };
            if (ts != null) {
                var body = new WithTicket<Payment.RemoteWork>(ts, work);
                var result = client.post().uri(url).body(body).retrieve().body(typeRef);
                Objects.requireNonNull(result, "TPC-C payment-remote response body unavailable");
                return result;
            } else {
                var result = client.post().uri(url).body(work).retrieve().body(typeRef);
                Objects.requireNonNull(result, "TPC-C payment-remote response body unavailable");
                return result;
            }
        });
    }

    public CustomerFinder.Customer doPaymentRemote(Payment.RemoteWork work, Long ts) {
        if (ts != null) {
            ticketRoutine.takeTicket(work.customerWarehouseId(), ts);
        }

        return payment.handleCustomer(work.customerWarehouseId(), work.customerDistrictId(), work.paymentAmount(),
                work.paymentWarehouseId(), work.paymentDistrictId());
    }

    public void doOrderStatus(Setup setup) {
        orderStatus.run(setup.worker().warehouseId());
    }

    public void doDelivery(Setup setup) {
        delivery.run(setup.worker().warehouseId());
    }

    public void doStockLevel(Setup setup) {
        int warehouseId = setup.worker().warehouseId();
        int lowerDistrictId = setup.worker().lowerDistrictId();
        int upperDistrictId = setup.worker().upperDistrictId();

        stockLevel.run(warehouseId, lowerDistrictId, upperDistrictId);
    }
}
