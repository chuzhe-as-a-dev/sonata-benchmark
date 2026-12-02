package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.service;

import cn.edu.sjtu.se.ipads.sonata.baselines.DbType;
import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction.PrimaryTxnContext;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

@Service
@cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE)
public class EpoxyPrimaryService extends EpoxySecondaryService {

    public static final long GC_INTERVAL_MS = 1000;
    private static Thread gcThread;

    public EpoxyPrimaryService(@Qualifier("pgDataSource") DataSource dataSource,
            @Qualifier("pgTxManager") PlatformTransactionManager transactionManager) {
        super(DbType.PG, dataSource, transactionManager);
    }

    public void enableGc() {
        if (gcThread != null && gcThread.isAlive()) {
            throw new IllegalStateException("GC thread is already running.");
        }

        gcThread = new Thread(() -> {
            boolean stop = false;
            while (true) {
                var activeTransactions = PrimaryTxnContext.getActiveTransactions();
                gc(activeTransactions);
                mysqlRestClient.post().uri("/epoxy/mysql/gc").body(activeTransactions).retrieve().toBodilessEntity();

                if (stop) {
                    break;
                }

                try {
                    //noinspection BusyWait
                    Thread.sleep(GC_INTERVAL_MS);
                } catch (InterruptedException e) {
                    stop = true;  // don't exit immediately, one more GC to leave only 1 version in the DB
                }
            }
        });
        gcThread.start();
    }

    public void disableGc() throws InterruptedException {
        gcThread.interrupt();
        gcThread.join();
    }
}
