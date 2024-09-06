package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.services;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.OrderLine;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loaders.PgLoader;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils.PgTables;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Distribution;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.NewOrder;
import cn.edu.sjtu.se.ipads.sonata.utils.SanityCheckers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.List;

@Service
@Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE)
public class TpccPgBranchService extends TpccBranchService {

    private final JdbcClient jdbcClient;

    public TpccPgBranchService(PgLoader loader, @Qualifier("pgDataSource") DataSource dataSource, PgTables tables) {
        super(loader, dataSource, tables);
        jdbcClient = JdbcClient.create(dataSource);
        SanityCheckers.pgInitCheck(jdbcClient);
    }

    @Override
    public void init(int whCount, boolean clearHistories) {
        super.init(whCount, clearHistories);
        SanityCheckers.pgInitCheck(jdbcClient);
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
