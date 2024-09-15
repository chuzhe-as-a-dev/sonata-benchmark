package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller.epoxy;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.epoxy.TpccMysqlEpoxyService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc/mysql/epoxy")
public class TpccMysqlEpoxyController extends TpccEpoxyBranchController {

    public TpccMysqlEpoxyController(TpccMysqlEpoxyService service) {
        super(service);
    }

}
