package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BaseService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.Order;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.MysqlLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import javax.sql.DataSource;
import java.util.List;

@Service
public class TpccMysqlService extends BaseService {
    private final Logger logger = LoggerFactory.getLogger(TpccMysqlService.class);

    private final MysqlLoader mysqlLoader;

    private final JdbcClient jdbcClient;
    private final NamedParameterJdbcTemplate jdbcTemplate;

    public TpccMysqlService(MysqlLoader mysqlLoader,
                            @Qualifier("mysqlDataSource") DataSource mysqlDataSource,
                            RestClient.Builder builder,
                            SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                            BenchmarkProperties benchmarkProperties,
                            ServerProperties serverProperties) {
        super(builder, seataRestTemplateInterceptor, benchmarkProperties, serverProperties);
        this.mysqlLoader = mysqlLoader;
        this.jdbcClient = JdbcClient.create(mysqlDataSource);
        this.jdbcTemplate = new NamedParameterJdbcTemplate(mysqlDataSource);
    }

    public void init(int whCount) {
        mysqlLoader.init(whCount);
    }

    @Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
    public void doNewOrder(Distribution dist) {
        var result = NewOrder.runPt1(dist, jdbcClient, jdbcTemplate);
        var orderLines = result.getLeft();

        // for each remote_warehouse -> items
        for (var work : result.getRight()) {
            int remoteWarehouseId = work.supplierWarehouseId();
            List<OrderLine> remoteOrderLines;

            boolean callPg = TpccWorkService.atPg(remoteWarehouseId, dist.numWarehouses(), dist.pgPercentage());
            if (callPg) {
                boolean ok;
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
                remoteOrderLines = NewOrder.newOrderRemote(work, jdbcClient, jdbcTemplate);
            }

            assert remoteOrderLines != null;
            orderLines.addAll(remoteOrderLines);
        }

        NewOrder.newOrderLocalPt2(orderLines, jdbcTemplate);
    }
}
