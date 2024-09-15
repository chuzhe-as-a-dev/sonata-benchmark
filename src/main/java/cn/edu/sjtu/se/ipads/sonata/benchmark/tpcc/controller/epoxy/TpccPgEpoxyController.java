package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller.TpccRootController;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.epoxy.TpccPgEpoxyService;
import cn.edu.sjtu.se.ipads.sonata.exception.GlobalTransactionAbort;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc/pg/epoxy")
public class TpccPgEpoxyController extends TpccEpoxyBranchController {

    public TpccPgEpoxyController(TpccPgEpoxyService service) {
        super(service);
    }

    @PostMapping("/unit-of-work")
    public boolean epoxyWorkUnit(@RequestBody TpccRootController.WorkRequest request) {
        try {
            ((TpccPgEpoxyService) service).doWork(request.distribution(), request.type());
            return true;
        } catch (GlobalTransactionAbort e) {
            return false;
        }
    }

}
