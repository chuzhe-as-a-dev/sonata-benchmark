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
public class TpccPgBranchService extends TpccBranchService {

    private final JdbcClient jdbcClient;

    public TpccPgBranchService(PgLoader loader, @Qualifier("pgDataSource") DataSource dataSource, PgTables tables) {
        super(loader, dataSource, tables);
        jdbcClient = JdbcClient.create(dataSource);

        // Aborting uncommitted prepared only here (not every time init is called), due to sharing helpers whose life
        // span exceeds individual transactions.
        SanityCheckers.pgInitCheck(jdbcClient);
    }

    @Override
    public void init(int whCount, boolean clearHistories) {
        super.init(whCount, clearHistories);
    }

    /*
     * @Transactional does not propagate up to parent classes, so we re-declare here. According to
     * https://github.com/spring-projects/spring-framework/issues/24291, this could be avoided with @TransactionConfig
     * in coming Spring 6.2.x.
     */

    @Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE)
    public void doNewOrder(Distribution dist) {
        super.doNewOrder(dist);
    }

    @Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE)
    public List<OrderLine> doNewOrderRemote(NewOrder.RemoteWork remoteWork) {
        return super.doNewOrderRemote(remoteWork);
    }

    @Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE)
    public void doPayment(Distribution dist) {
        super.doPayment(dist);
    }

    @Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE)
    public void doOrderStatus(Distribution dist) {
        super.doOrderStatus(dist);
    }

    @Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE)
    public void doDelivery(Distribution dist) {
        super.doDelivery(dist);
    }

    @Transactional(value = "pgTxManager", isolation = Isolation.SERIALIZABLE)
    public void doStockLevel(Distribution dist) {
        super.doStockLevel(dist);
    }
}
