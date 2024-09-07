package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controllers;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.services.TpccMysqlService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tpcc/mysql")
public class TpccMysqlController extends TpccBranchController {
    public TpccMysqlController(TpccMysqlService service) {
        super(service);
    }
}
