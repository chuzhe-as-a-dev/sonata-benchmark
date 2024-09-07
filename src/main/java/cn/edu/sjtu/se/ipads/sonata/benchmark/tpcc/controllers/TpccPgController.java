package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controllers;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.services.TpccPgService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc/pg")
public class TpccPgController extends TpccBranchController {
    public TpccPgController(TpccPgService service) {
        super(service);
    }
}
