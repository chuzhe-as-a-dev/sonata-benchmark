package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.ticket.Routine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import javax.sql.DataSource;
import java.util.List;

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

    public void init(int whCount, boolean clearHistories) {
        loader.init(whCount, clearHistories);
        ticketRoutine.reset();
    }

    public void doNewOrder(Distribution dist, Long ts) {
        if (ts != null) {
            ticketRoutine.takeTicket(dist.warehouseId(), ts);
        }

        newOrder.run(dist.warehouseId(), dist.numWarehouses(), dist.remoteItemChance(), (NewOrder.RemoteWork work) -> {
            int remoteWarehouseId = work.supplierWarehouseId();
            boolean callPg = Routines.atPg(remoteWarehouseId, dist.numWarehouses(), dist.pgPercentage());
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            String url = callPg ? "/tpcc/pg/new-order-remote" : "/tpcc/mysql/new-order-remote";
            if (ts != null) {
                url += "-ticket";
            }

            try {
                var typeRef = new ParameterizedTypeReference<List<OrderLine>>() {
                };
                if (ts != null) {
                    var body = new WithTicket<NewOrder.RemoteWork>(ts, work);
                    return client.post().uri(url).body(body).retrieve().body(typeRef);
                } else {
                    return client.post().uri(url).body(work).retrieve().body(typeRef);
                }
            } catch (RestClientResponseException e) {
                log.error("New order remote portion at a {} warehouse failed in an unknown manner",
                        callPg ? "PostgreSQL" : "MySQL");
                throw e;
            }
        });
    }

    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork work, Long ts) {
        if (ts != null) {
            ticketRoutine.takeTicket(work.supplierWarehouseId(), ts);
        }

        return newOrder.handleRemoteItems(work);
    }

    public void doPayment(Distribution dist, Long ts) {
        if (ts != null) {
            ticketRoutine.takeTicket(dist.warehouseId(), ts);
        }

        payment.run(dist.warehouseId(), dist.numWarehouses(), work -> {
            int remoteWarehouseId = work.customerWarehouseId();
            boolean callPg = Routines.atPg(remoteWarehouseId, dist.numWarehouses(), dist.pgPercentage());
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            String url = callPg ? "/tpcc/pg/payment-remote" : "/tpcc/mysql/payment-remote";
            if (ts != null) {
                url += "-ticket";
            }

            try {
                if (ts != null) {
                    var body = new WithTicket<Payment.RemoteWork>(ts, work);
                    return client.post().uri(url).body(body).retrieve().body(CustomerFinder.Customer.class);
                } else {
                    return client.post().uri(url).body(work).retrieve().body(CustomerFinder.Customer.class);
                }
            } catch (RestClientResponseException e) {
                log.error("Payment remote portion at a {} warehouse failed in an unknown manner",
                        callPg ? "PostgreSQL" : "MySQL");
                throw e;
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

    public void doOrderStatus(Distribution dist) {
        orderStatus.run(dist.warehouseId());
    }

    public void doDelivery(Distribution dist) {
        delivery.run(dist.warehouseId());
    }

    public void doStockLevel(Distribution dist) {
        stockLevel.run(dist.warehouseId(), dist.lowerDistrictId(), dist.upperDistrictId());
    }
}
