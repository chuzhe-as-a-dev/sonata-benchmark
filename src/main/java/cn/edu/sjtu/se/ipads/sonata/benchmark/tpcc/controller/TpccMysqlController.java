package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccMysqlEpoxyService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccMysqlService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc/mysql")
public class TpccMysqlController extends TpccBranchController {
    public TpccMysqlController(TpccMysqlService ordinary, TpccMysqlEpoxyService epoxy) {
        super(ordinary, epoxy);
    }
}
