package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controllers;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.services.TpccMysqlBranchService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc/mysql")
public class TpccMysqlBranchController extends TpccBranchController {
    public TpccMysqlBranchController(TpccMysqlBranchService service) {
        super(service);
    }
}
