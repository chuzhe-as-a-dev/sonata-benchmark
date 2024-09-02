package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.services;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.MysqlLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.MysqlTables;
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
@Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
public class TpccMysqlBranchService extends TpccBranchService {
    public TpccMysqlBranchService(MysqlLoader loader, @Qualifier("mysqlDataSource") DataSource dataSource,
                                  MysqlTables tables) {
        super(loader, dataSource, tables);
    }

    /*
     * @Transactional does not propagate up to parent classes, so we re-declare here
     */

    public void doNewOrder(Distribution dist) {
        super.doNewOrder(dist);
    }

    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork work) {
        return super.doNewOrderRemote(work);
    }
}
