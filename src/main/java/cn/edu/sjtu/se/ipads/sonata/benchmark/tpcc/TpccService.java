package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BaseService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.LoaderBase;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.LoaderMysql;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.Tables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import javax.sql.DataSource;
import java.util.List;

public class TpccService extends BaseService {
    private final LoaderBase loader;
    private final NewOrder newOrder;

    public TpccService(LoaderBase loader, DataSource dataSource, Tables tables, RestClient.Builder builder,
                       SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                       BenchmarkProperties benchmarkProperties, ServerProperties serverProperties) {
        super(builder, seataRestTemplateInterceptor, benchmarkProperties, serverProperties);
        this.loader = loader;
        this.newOrder = new NewOrder(tables, dataSource);
    }

    public void init(int whCount, boolean clearHistories) {
        loader.init(whCount, clearHistories);
    }

    public void doNewOrder(Distribution dist) {
        var result = newOrder.runPt1(dist);
        var orderLines = result.getLeft();

        // for each remote_warehouse -> items
        for (var work : result.getRight()) {
            int remoteWarehouseId = work.supplierWarehouseId();
            List<OrderLine> remoteOrderLines;

            boolean callPg = TpccWorkService.atPg(remoteWarehouseId, dist.numWarehouses(), dist.pgPercentage());
            String url = callPg ? "/tpcc/new-order-remote/pg" : "/tpcc/new-order-remote/mysql";
            RestClient client = callPg ? pgRestClient : mysqlRestClient;
            try {
                var typeRef = new ParameterizedTypeReference<List<OrderLine>>() {
                };
                remoteOrderLines = client.post().uri(url).body(work).retrieve().body(typeRef);
            } catch (RestClientResponseException e) {
                logger.error("New order remote portion at a {} warehouse failed in an unknown manner",
                        callPg ? "PostgreSQL" : "MySQL");
                throw e;
            }

            if (remoteOrderLines == null) {
                throw new GlobalTransactionAbort("New order abort due to remote portion failure");
            }

            orderLines.addAll(remoteOrderLines);
        }

        newOrder.newOrderLocalPt2(orderLines);
    }

    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork work) {
        return newOrder.newOrderRemote(work);
    }
}
