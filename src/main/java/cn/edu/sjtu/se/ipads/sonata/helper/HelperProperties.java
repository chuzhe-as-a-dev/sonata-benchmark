package cn.edu.sjtu.se.ipads.sonata.helper;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Setter
@Getter
@ConfigurationProperties(prefix = "seata.sonata")
public class HelperProperties {
    private String dummyTable;
    private int dummyTableSize;
}
