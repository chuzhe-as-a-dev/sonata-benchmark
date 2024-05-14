package cn.edu.sjtu.se.ipads.services;

import com.alibaba.cloud.seata.rest.SeataRestTemplateInterceptor;
import com.alibaba.cloud.seata.web.SeataHandlerInterceptor;
import io.seata.core.context.RootContext;
import io.seata.spring.annotation.GlobalTransactional;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.context.request.WebRequest;

@SpringBootApplication
@RestController
public class App {

    private final Log log = LogFactory.getLog(App.class);

    private final MysqlService mysqlService;
    private final PgService pgService;

    private final RestClient restClient;

    public App(MysqlService mysqlService, PgService pgService, RestClient.Builder builder, SeataRestTemplateInterceptor seataRestTemplateInterceptor) {
        this.mysqlService = mysqlService;
        this.pgService = pgService;
        this.restClient = builder
                .clone() // avoid global customization
                .requestInterceptor(seataRestTemplateInterceptor)
                .baseUrl("http://localhost:8080")
                .build();
    }

    public static void main(String[] args) {
        SpringApplication.run(App.class, args);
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
    public String setPgValue(String key, int value, WebRequest request) {
        pgService.setValueForTwice(key, value);
        return "Done!";
    }

    @PutMapping("/both")
    @GlobalTransactional(timeoutMills = 5000)
    public String setBothValue(String key, String value) throws InterruptedException {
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
