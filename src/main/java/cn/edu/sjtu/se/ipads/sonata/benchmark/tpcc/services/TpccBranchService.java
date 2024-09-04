package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.services;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BaseService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.Loader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Routines;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.*;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import javax.sql.DataSource;
import java.util.List;

public class TpccBranchService extends BaseService {
    private final Loader loader;
    private final NewOrder newOrder;
    private final Payment payment;
    private final Delivery delivery;
    private final OrderStatus orderStatus;
    private final StockLevel stockLevel;

    public TpccBranchService(Loader loader, DataSource dataSource, Tables tables) {
        this.loader = loader;
        this.newOrder = new NewOrder(tables, dataSource);
        this.payment = new Payment(tables, dataSource);
        this.delivery = new Delivery(tables, dataSource);
        this.orderStatus = new OrderStatus(tables, dataSource);
        this.stockLevel = new StockLevel(tables, dataSource);
    }

    public void init(int whCount, boolean clearHistories) {
        loader.init(whCount, clearHistories);
    }

    public void doNewOrder(Distribution dist) {
        newOrder.run(dist.warehouseId(), dist.numWarehouses(), dist.remoteItemChance(),
                (NewOrder.RemoteWork remoteWork) -> {
                    int remoteWarehouseId = remoteWork.supplierWarehouseId();
                    boolean callPg = Routines.atPg(remoteWarehouseId, dist.numWarehouses(), dist.pgPercentage());
                    RestClient client = callPg ? pgRestClient : mysqlRestClient;
                    String url = callPg ? "/tpcc/pg/new-order-remote" : "/tpcc/mysql/new-order-remote";
                    try {
                        var typeRef = new ParameterizedTypeReference<List<OrderLine>>() {
                        };
                        return client.post().uri(url).body(remoteWork).retrieve().body(typeRef);
                    } catch (RestClientResponseException e) {
                        logger.error("New order remote portion at a {} warehouse failed in an unknown manner",
                                callPg ? "PostgreSQL" : "MySQL");
                        throw e;
                    }
                });
    }

    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork remoteWork) {
        return newOrder.handleRemoteItems(remoteWork);
    }

    public void doPayment(Distribution dist) {
        payment.run(dist.warehouseId(), dist.numWarehouses(), remoteWork -> {
            int remoteWarehouseId = remoteWork.customerWarehouseId();
            boolean callPg = Routines.atPg(remoteWarehouseId, dist.numWarehouses(), dist.pgPercentage());
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            String url = callPg ? "/tpcc/pg/payment-remote" : "/tpcc/mysql/payment-remote";
            try {
                return client.post().uri(url).body(remoteWork).retrieve().body(CustomerFinder.Customer.class);
            } catch (RestClientResponseException e) {
                logger.error("Payment remote portion at a {} warehouse failed in an unknown manner",
                        callPg ? "PostgreSQL" : "MySQL");
                throw e;
            }
        });
    }

    public CustomerFinder.Customer doPaymentRemote(Payment.RemoteWork remoteWork) {
        return payment.handleCustomer(remoteWork.customerWarehouseId(), remoteWork.customerDistrictId(),
                remoteWork.paymentAmount(), remoteWork.paymentWarehouseId(), remoteWork.paymentDistrictId());
    }

    public void doDelivery(Distribution dist) {
        delivery.run(dist.warehouseId());
    }

    public void doOrderStatus(Distribution dist) {
        orderStatus.run(dist.warehouseId());
    }

    public void doStockLevel(Distribution dist) {
        stockLevel.run(dist.warehouseId(), dist.lowerDistrictId(), dist.upperDistrictId());
    }
}
