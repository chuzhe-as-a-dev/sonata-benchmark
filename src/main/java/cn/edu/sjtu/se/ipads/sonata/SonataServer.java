package cn.edu.sjtu.se.ipads.sonata;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.service.TpccRootService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
@RestController
public class SonataServer implements ApplicationRunner {

    private final TpccRootService tpccRootService;

    public SonataServer(TpccRootService tpccRootService) {
        this.tpccRootService = tpccRootService;
    }

    public static void main(String[] args) {
        SpringApplication.run(SonataServer.class, args);
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        tpccRootService.resetAndDump(40);
//        tpccRootService.dropTables(40);
//        tpccRootService.restore(40);
    }

}
