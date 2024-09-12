package cn.edu.sjtu.se.ipads.sonata.benchmark.micro.service;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.OutboundService;
import cn.edu.sjtu.se.ipads.sonata.epoxy.PgTxnContext;
import org.springframework.stereotype.Service;

@Service
public class MicroPgEpoxyService extends OutboundService {

    private final MicroEpoxyDelegate epoxyDelegate;

    public MicroPgEpoxyService(MicroEpoxyDelegate epoxyDelegate) {
        this.epoxyDelegate = epoxyDelegate;
    }

    public void init(int tables, int tableSize) {
    }

    public void doWork(int pgPercentage, int branches, int readsPerBranch, int writesPerBranch, int tableSize) {
        PgTxnContext pgTxnContext = epoxyDelegate.pgTxnPart(pgPercentage, branches, readsPerBranch, writesPerBranch,
                tableSize);
        pgTxnContext.commit((keysWithCtx) -> mysqlRestClient.post()
                .uri("/micro/mysql/epoxy/commit")
                .body(keysWithCtx)
                .retrieve()
                .toBodilessEntity(), (keysWithCtx) -> pgRestClient.post()
                .uri("/micro/pg/epoxy/commit")
                .body(keysWithCtx)
                .retrieve()
                .toBodilessEntity());
    }

}
