package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.util.TicketUtil;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.util.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.*;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import javax.sql.DataSource;
import java.util.List;

public class TpccBranchService extends OutboundService {
    public record TicketedRemoteWork<Work>(long ticket, Work work) {
    }

    private final Loader loader;
    private final NewOrder newOrder;
    private final Payment payment;
    private final Delivery delivery;
    private final OrderStatus orderStatus;
    private final StockLevel stockLevel;
    private final TicketUtil ticketUtil;

    public TpccBranchService(Loader loader, DataSource dataSource, Tables tables) {
        this.loader = loader;
        this.newOrder = new NewOrder(tables, dataSource);
        this.payment = new Payment(tables, dataSource);
        this.delivery = new Delivery(tables, dataSource);
        this.orderStatus = new OrderStatus(tables, dataSource);
        this.stockLevel = new StockLevel(tables, dataSource);
        this.ticketUtil = new TicketUtil(dataSource);
    }

    public void init(int whCount, boolean clearHistories) {
        loader.init(whCount, clearHistories);
    }

    public void doNewOrder(Distribution dist, boolean ticket) {
        long ts = System.currentTimeMillis();
        if (ticket) {
            ticketUtil.takeTicket(dist.warehouseId(), ts);
        }

        newOrder.run(dist.warehouseId(), dist.numWarehouses(), dist.remoteItemChance(),
                (NewOrder.RemoteWork remoteWork) -> {
                    int remoteWarehouseId = remoteWork.supplierWarehouseId();
                    boolean callPg = Routines.atPg(remoteWarehouseId, dist.numWarehouses(), dist.pgPercentage());
                    RestClient client = callPg ? pgRestClient : mysqlRestClient;
                    String url = callPg ? "/tpcc/pg/new-order-remote" : "/tpcc/mysql/new-order-remote";
                    if (ticket) {
                        url += "-ticket";
                    }

                    try {
                        var typeRef = new ParameterizedTypeReference<List<OrderLine>>() {
                        };
                        if (ticket) {
                            var body = new TicketedRemoteWork<NewOrder.RemoteWork>(ts, remoteWork);
                            return client.post().uri(url).body(body).retrieve().body(typeRef);
                        } else {
                            return client.post().uri(url).body(remoteWork).retrieve().body(typeRef);
                        }
                    } catch (RestClientResponseException e) {
                        logger.error("New order remote portion at a {} warehouse failed in an unknown manner",
                                callPg ? "PostgreSQL" : "MySQL");
                        throw e;
                    }
                });
    }

    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork remoteWork, Long ts) {
        if (ts != null) {
            ticketUtil.takeTicket(remoteWork.supplierWarehouseId(), ts);
        }

        return newOrder.handleRemoteItems(remoteWork);
    }

    public void doPayment(Distribution dist, boolean ticket) {
        long ts = System.currentTimeMillis();
        if (ticket) {
            ticketUtil.takeTicket(dist.warehouseId(), ts);
        }

        payment.run(dist.warehouseId(), dist.numWarehouses(), remoteWork -> {
            int remoteWarehouseId = remoteWork.customerWarehouseId();
            boolean callPg = Routines.atPg(remoteWarehouseId, dist.numWarehouses(), dist.pgPercentage());
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            String url = callPg ? "/tpcc/pg/payment-remote" : "/tpcc/mysql/payment-remote";
            if (ticket) {
                url += "-ticket";
            }

            try {
                if (ticket) {
                    var body = new TicketedRemoteWork<Payment.RemoteWork>(ts, remoteWork);
                    return client.post().uri(url).body(body).retrieve().body(CustomerFinder.Customer.class);
                } else {
                    return client.post().uri(url).body(remoteWork).retrieve().body(CustomerFinder.Customer.class);
                }
            } catch (RestClientResponseException e) {
                logger.error("Payment remote portion at a {} warehouse failed in an unknown manner",
                        callPg ? "PostgreSQL" : "MySQL");
                throw e;
            }
        });
    }

    public CustomerFinder.Customer doPaymentRemote(Payment.RemoteWork remoteWork, Long ts) {
        if (ts != null) {
            ticketUtil.takeTicket(remoteWork.customerWarehouseId(), ts);
        }

        return payment.handleCustomer(remoteWork.customerWarehouseId(), remoteWork.customerDistrictId(),
                remoteWork.paymentAmount(), remoteWork.paymentWarehouseId(), remoteWork.paymentDistrictId());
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
