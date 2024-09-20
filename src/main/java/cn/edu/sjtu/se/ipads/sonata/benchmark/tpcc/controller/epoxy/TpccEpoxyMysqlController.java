package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.branch.epoxy.TpccEpoxyMysqlService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc/epoxy/mysql")
public class TpccEpoxyMysqlController extends TpccEpoxyBranchController {

    public TpccEpoxyMysqlController(TpccEpoxyMysqlService service) {
        super(service);
    }

}
