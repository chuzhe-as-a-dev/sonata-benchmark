package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.controller;

import cn.edu.sjtu.se.ipads.sonata.benchmark.Mode;
import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccControlService;
import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@RequestMapping("/tpcc")
@ConditionalOnSonataRole(cn.edu.sjtu.se.ipads.sonata.role.SonataRole.LOAD_GENERATOR)
public class TpccControlController {
    private final TpccControlService controlService;

    public TpccControlController(TpccControlService controlService) {
        this.controlService = controlService;
    }

    @PostMapping("/init")
    public void init(int warehouses, boolean clearHistories, Optional<Boolean> skipItemLoad,
            Optional<Integer> concurrency, Mode mode) throws Exception {
        controlService.init(warehouses, clearHistories, skipItemLoad, concurrency, mode);
    }

    @PostMapping("/restore")
    public void restore(int warehouses, Mode mode) throws Exception {
        controlService.restore(warehouses, mode);
    }

    @PostMapping("/dump")
    public void dump(int warehouses, Mode mode) throws Exception {
        controlService.dump(warehouses, mode);
    }

    @PostMapping("/drop-tables")
    public void dropTables(int warehouses, Mode mode) {
        controlService.dropTables(warehouses, mode);
    }

    @PostMapping("/reset-and-dump")
    public void resetAndDump(int warehouses, Optional<Boolean> skipItemLoad, Optional<Integer> concurrency,
            Mode mode) throws Exception {
        controlService.resetAndDump(warehouses, skipItemLoad, concurrency, mode);
    }

    @PostMapping("/reset-and-dump-if-not-restorable")
    public void resetAndDumpIfNotRestorable(int warehouses, Optional<Boolean> skipItemLoad,
            Optional<Integer> concurrency, Mode mode) throws Exception {
        controlService.resetAndDumpIfNotRestorable(warehouses, skipItemLoad, concurrency, mode);
    }
}
