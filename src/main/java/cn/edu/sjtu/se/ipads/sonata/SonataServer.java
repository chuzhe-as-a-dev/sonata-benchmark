package cn.edu.sjtu.se.ipads.sonata;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
@RestController
public class SonataServer {

    public static void main(String[] args) {
        SpringApplication.run(SonataServer.class, args);
    }

}
