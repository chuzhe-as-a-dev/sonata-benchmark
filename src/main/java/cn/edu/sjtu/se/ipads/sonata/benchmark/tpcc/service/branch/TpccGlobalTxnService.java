package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.work.Setup;
import io.seata.spring.annotation.GlobalTransactional;

public class TpccGlobalTxnService {
    private final TpccBranchService branchService;

    public TpccGlobalTxnService(TpccBranchService branchService) {
        this.branchService = branchService;
    }

    @GlobalTransactional(timeoutMills = 10000)
    public void newOrder(Setup setup, Long ts) {
        branchService.doNewOrderTxn(setup, ts);
    }

    @GlobalTransactional(timeoutMills = 10000)
    public void payment(Setup setup, Long ts) {
        branchService.doPaymentTxn(setup, ts);
    }

}
