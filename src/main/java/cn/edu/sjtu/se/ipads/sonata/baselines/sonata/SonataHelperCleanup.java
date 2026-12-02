package cn.edu.sjtu.se.ipads.sonata.baselines.sonata;

import cn.edu.sjtu.se.ipads.sonata.baselines.seata.XaRecover;
import lombok.extern.slf4j.Slf4j;
import org.apache.seata.rm.datasource.xa.DataSourceProxyXA;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.Set;

// Rolls back the helper transactions earlier incarnations left prepared, and releases this one's at shutdown
@Slf4j
public final class SonataHelperCleanup implements DisposableBean {
    private static final long POLL_MILLIS = 1000;

    private final JdbcClient jdbcClient;
    private final DataSourceProxyXA seataDataSource;
    private final List<String> helpersOfEarlierIncarnations;
    private final Set<String> branchesOfEarlierIncarnations;

    public SonataHelperCleanup(DataSource dataSource, DataSourceProxyXA seataDataSource) {
        this.jdbcClient = JdbcClient.create(dataSource);
        this.seataDataSource = seataDataSource;
        this.helpersOfEarlierIncarnations = preparedHelpers();
        this.branchesOfEarlierIncarnations = XaRecover.preparedBranches(seataDataSource);
        if (!helpersOfEarlierIncarnations.isEmpty()) {
            Thread.ofVirtual().name("sonata-helper-cleanup").start(this::rollBackHelpersOnceBranchesFinish);
        }
    }

    private List<String> preparedHelpers() {
        // language=PostgreSQL
        return jdbcClient.sql("select gid from pg_prepared_xacts")
                .query(String.class)
                .list()
                .stream()
                .filter(SonataHelperCleanup::isHelperId)
                .toList();
    }

    // Helper ids are random ints, unlike the formatted xids of XA branches
    private static boolean isHelperId(String gid) {
        try {
            Integer.parseInt(gid);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // The branches of earlier incarnations rely on the helpers until the TC finishes them
    private void rollBackHelpersOnceBranchesFinish() {
        while (branchesOfEarlierIncarnationsRemain()) {
            try {
                Thread.sleep(POLL_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        log.warn("Rolling back {} prepared Sonata helper transaction(s) of earlier incarnations",
                helpersOfEarlierIncarnations.size());
        for (String helperId : helpersOfEarlierIncarnations) {
            // language=PostgreSQL
            jdbcClient.sql("rollback prepared '%s'".formatted(helperId)).update(); // cannot run as prepared stmt
        }
    }

    private boolean branchesOfEarlierIncarnationsRemain() {
        try {
            return !Collections.disjoint(branchesOfEarlierIncarnations, XaRecover.preparedBranches(seataDataSource));
        } catch (RuntimeException e) {
            log.warn("Failed to check the branches prepared at startup", e);
            return true;
        }
    }

    @Override
    public void destroy() throws SQLException {
        seataDataSource.releaseAllHelpers();
    }
}
