package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BaseService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.LoaderMysql;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.TablesMysql;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import javax.sql.DataSource;
import java.util.List;

@Service
public class TpccMysqlService extends BaseService {
    private final LoaderMysql loaderMysql;
    private final NewOrder newOrder;

    public TpccMysqlService(LoaderMysql loaderMysql,
                            @Qualifier("mysqlDataSource") DataSource mysqlDataSource,
                            RestClient.Builder builder,
                            SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                            BenchmarkProperties benchmarkProperties,
                            ServerProperties serverProperties, TablesMysql tablesMysql) {
        super(builder, seataRestTemplateInterceptor, benchmarkProperties, serverProperties);
        this.loaderMysql = loaderMysql;
        this.newOrder = new NewOrder(tablesMysql, mysqlDataSource);
    }

    public void init(int whCount, boolean clearHistories) {
        loaderMysql.init(whCount, clearHistories);
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void doNewOrder(Distribution dist) {
        var result = newOrder.runPt1(dist);
        var orderLines = result.getLeft();

        // for each remote_warehouse -> items
        for (var work : result.getRight()) {
            int remoteWarehouseId = work.supplierWarehouseId();
            List<OrderLine> remoteOrderLines;

            boolean atPg = TpccWorkService.atPg(remoteWarehouseId, dist.numWarehouses(), dist.pgPercentage());
            if (atPg) {
                try {
                    var typeRef = new ParameterizedTypeReference<List<OrderLine>>() {
                    };
                    remoteOrderLines = pgRestClient.post()
                            .uri("/tpcc/new-order-remote/pg")
                            .body(work)
                            .retrieve()
                            .body(typeRef);
                } catch (RestClientResponseException e) {
                    logger.error("New order remote portion at a PostgreSQL warehouse failed in an unknown manner");
                    throw e;
                }
            } else {
                remoteOrderLines = newOrder.newOrderRemote(work);
            }

            assert remoteOrderLines != null;
            orderLines.addAll(remoteOrderLines);
        }

        newOrder.newOrderLocalPt2(orderLines);
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork work) {
        return newOrder.newOrderRemote(work);
    }
}
