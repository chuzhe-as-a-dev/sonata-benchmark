package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controllers;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.services.TpccPgBranchService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc/pg")
public class TpccPgBranchController extends TpccBranchController {
    public TpccPgBranchController(TpccPgBranchService service) {
        super(service);
    }
}
