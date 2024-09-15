package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller.TpccRootController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.epoxy.TpccEpoxyPgService;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionRollbackException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc/epoxy/pg")
public class TpccEpoxyPgController extends TpccEpoxyBranchController {

    public TpccEpoxyPgController(TpccEpoxyPgService service) {
        super(service);
    }

    @PostMapping("/unit-of-work")
    public boolean epoxyWorkUnit(@RequestBody TpccRootController.WorkRequest request) {
        try {
            ((TpccEpoxyPgService) service).doWork(request.distribution(), request.type());
            return true;
        } catch (GlobalTransactionRollbackException e) {
            return false;
        }
    }

}
