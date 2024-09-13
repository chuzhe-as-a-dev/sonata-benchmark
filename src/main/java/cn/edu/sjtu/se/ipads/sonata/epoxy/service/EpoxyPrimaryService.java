package cn.edu.sjtu.se.ipads.sonata.epoxy.service;

import cn.edu.sjtu.se.ipads.sonata.epoxy.PrimaryTxnContext;
import cn.edu.sjtu.se.ipads.sonata.util.DbType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;

@Service
public class EpoxyPrimaryService extends EpoxySecondaryService {

    public static final long GC_INTERVAL_MS = 1000;
    private static Thread gcThread;

    public EpoxyPrimaryService(@Qualifier("pgDataSource") DataSource dataSource) {
        super(dataSource, DbType.PG);
    }

    public void enableGc() {
        gcThread = new Thread(() -> {
            while (true) {
                var activeTransactions = PrimaryTxnContext.getActiveTransactions();
                gc(activeTransactions);
                mysqlRestClient.post()
                        .uri("/epoxy/mysql/gc")
                        .body(activeTransactions)
                        .retrieve()
                        .toBodilessEntity();
                try {
                    Thread.sleep(GC_INTERVAL_MS);
                } catch (InterruptedException e) {
                    return;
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
