package cn.edu.sjtu.se.ipads.sonata.benchmark;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "sonata.benchmark")
public class BenchmarkProperties {
    private String aggregateServiceHost;
    private String mysqlServiceHost;
    private String pgServiceHost;
}
