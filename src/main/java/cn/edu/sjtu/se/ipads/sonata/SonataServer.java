package cn.edu.sjtu.se.ipads.sonata;

import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import io.seata.spring.annotation.GlobalTransactional;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

@SpringBootApplication
@RestController
public class SonataServer {

    private final Log log = LogFactory.getLog(SonataServer.class);

    private final MysqlService mysqlService;
    private final PgService pgService;

    private final RestClient restClient;

    public SonataServer(MysqlService mysqlService,
                        PgService pgService,
                        RestClient.Builder builder,
                        SeataRestTemplateInterceptor seataRestTemplateInterceptor,
                        ServerProperties serverProperties) {
        this.mysqlService = mysqlService;
        this.pgService = pgService;
        this.restClient = builder
                .clone() // avoid global customization
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://localhost:" + serverProperties.getPort())
                .build();
    }

    public static void main(String[] args) {
        SpringApplication.run(SonataServer.class, args);
    }

    @GetMapping("/hello")
    public String hello(@RequestParam(value = "name", defaultValue = "World") String name) {
        return String.format("Hello %s!", name);
    }

    @GetMapping("/mysql")
    @GlobalTransactional
    public String getMysqlValue(String key) {
        var val = mysqlService.getValueFor(key);
        if (val.isEmpty()) {
            return String.format("No matching value for %s", key);
        }
        return String.format("Corresponding value is %s", val);
    }

    @PutMapping("/mysql")
    @GlobalTransactional(timeoutMills = 5000)
    public String setMysqlValue(String key, int value) {
        mysqlService.setValueForTwice(key, value);
        return "Done!";
    }

    @PutMapping("/pg")
    @GlobalTransactional(timeoutMills = 5000)
    public String setPgValue(String key, int value) {
        pgService.setValueForTwice(key, value);
        return "Done!";
    }

    @PutMapping("/both")
    @GlobalTransactional(timeoutMills = 5000)
    public String setBothValue(String key, String value) {
        MultiValueMap<String, String> params = new org.springframework.util.LinkedMultiValueMap<>();
        params.add("key", key);
        params.add("value", value);

        String mysqlResult = restClient.put().uri("/mysql").body(params).retrieve().body(String.class);
        log.info(String.format("mysql rest call: %s", mysqlResult));

        String pgResult = restClient.put().uri("/pg").body(params).retrieve().body(String.class);
        log.info(String.format("pg rest call: %s", pgResult));

        return "Done!";
    }
}
