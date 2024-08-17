package cn.edu.sjtu.se.ipads.sonata.benchmark.epoxy;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "sonata.benchmark.epoxy.hotel")
public class HotelProperties {
    private String aggregateServiceHost;
    private String mysqlServiceHost;
    private String pgServiceHost;

    public String getMysqlServiceHost() {
        return mysqlServiceHost;
    }

    public void setMysqlServiceHost(String mysqlServiceHost) {
        this.mysqlServiceHost = mysqlServiceHost;
    }

    public String getPgServiceHost() {
        return pgServiceHost;
    }

    public void setPgServiceHost(String pgServiceHost) {
        this.pgServiceHost = pgServiceHost;
    }

    public String getAggregateServiceHost() {
        return aggregateServiceHost;
    }

    public void setAggregateServiceHost(String aggregateServiceHost) {
        this.aggregateServiceHost = aggregateServiceHost;
    }
}
