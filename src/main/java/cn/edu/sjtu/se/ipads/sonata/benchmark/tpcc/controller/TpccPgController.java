package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccPgEpoxyService;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccPgService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc/pg")
public class TpccPgController extends TpccBranchController {
    public TpccPgController(TpccPgService ordinary, TpccPgEpoxyService epoxy) {
        super(ordinary, epoxy);
    }
}
