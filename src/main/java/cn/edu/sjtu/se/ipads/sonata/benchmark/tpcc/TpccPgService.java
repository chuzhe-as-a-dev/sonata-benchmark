package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.LoaderPg;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.TablesPg;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder;
import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import javax.sql.DataSource;
import java.util.List;

@Service
@Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE, timeout = 10)
public class TpccPgService extends TpccService {
    public TpccPgService(LoaderPg loaderPg, @Qualifier("pgDataSource") DataSource dataSource, TablesPg tablesPg,
                         RestClient.Builder builder, SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                         BenchmarkProperties benchmarkProperties, ServerProperties serverProperties) {
        super(loaderPg, dataSource, tablesPg, builder, seataRestTemplateInterceptor, benchmarkProperties,
                serverProperties);
    }

    /*
    It seems that these methods should explicitly exist for @Transactional to apply
     */

    public void doNewOrder(Distribution dist) {
        super.doNewOrder(dist);
    }

    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork work) {
        return super.doNewOrderRemote(work);
    }
}
