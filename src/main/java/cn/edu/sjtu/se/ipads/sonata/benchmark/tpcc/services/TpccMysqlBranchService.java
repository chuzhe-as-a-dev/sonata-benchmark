package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.services;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.MysqlLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.MysqlTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.List;

@Service
@Transactional(value = "mysqlTxManager", isolation = Isolation.SERIALIZABLE)
public class TpccMysqlBranchService extends TpccBranchService {
    private final JdbcClient jdbcClient;

    public TpccMysqlBranchService(MysqlLoader loader, @Qualifier("mysqlDataSource") DataSource dataSource,
                                  MysqlTables tables) {
        super(loader, dataSource, tables);
        jdbcClient = JdbcClient.create(dataSource);
    }

    @Override
    public void init(int whCount, boolean clearHistories) {
        super.init(whCount, clearHistories);

        // Purge binary logs to avoid out-of-disk-space
        jdbcClient.sql("purge binary logs before now()").update();
    }

    /*
     * @Transactional does not propagate up to parent classes, so we re-declare here. According to
     * https://github.com/spring-projects/spring-framework/issues/24291, this could be avoided with @TransactionConfig
     * in coming Spring 6.2.x.
     */

    public void doNewOrder(Distribution dist) {
        super.doNewOrder(dist);
    }

    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork remoteWork) {
        return super.doNewOrderRemote(remoteWork);
    }

    public void doPayment(Distribution dist) {
        super.doPayment(dist);
    }

    public void doOrderStatus(Distribution dist) {
        super.doOrderStatus(dist);
    }

    public void doStockLevel(Distribution dist) {
        super.doStockLevel(dist);
    }
}
