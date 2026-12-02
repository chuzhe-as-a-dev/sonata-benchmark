package cn.edu.sjtu.se.ipads.sonata;

import org.apache.seata.spring.boot.autoconfigure.SeataSpringFenceAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.autoconfigure.jooq.JooqAutoConfiguration;
import org.springframework.web.bind.annotation.RestController;

// Sonata uses neither jOOQ nor TCC fences; their auto-configurations may not find unique role-specific data-access beans.
@SpringBootApplication(exclude = {JooqAutoConfiguration.class, SeataSpringFenceAutoConfiguration.class})
@ConfigurationPropertiesScan
@RestController
public class SonataServer {

    public static void main(String[] args) {
        SpringApplication.run(SonataServer.class, args);
    }

}
