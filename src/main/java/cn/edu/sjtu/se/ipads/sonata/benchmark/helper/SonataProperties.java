package cn.edu.sjtu.se.ipads.sonata.benchmark.helper;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Setter
@Getter
@ConfigurationProperties(prefix = "seata")
public class SonataProperties {
    private int sonataDummyTableSize;
    private String sonataMysqlDummyTable;
    private String sonataPgDummyTable;
}
