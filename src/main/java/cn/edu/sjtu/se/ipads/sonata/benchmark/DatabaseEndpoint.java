package cn.edu.sjtu.se.ipads.sonata.benchmark;

import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;

import java.net.URI;

public record DatabaseEndpoint(String host, int port) {

    public static DatabaseEndpoint from(DataSourceProperties properties, int defaultPort) {
        String url = properties.getUrl();
        if (url == null || !url.startsWith("jdbc:")) {
            throw new IllegalArgumentException("A JDBC URL is required for database CLI operations");
        }

        URI uri = URI.create(url.substring("jdbc:".length()));
        int port = uri.getPort() >= 0 ? uri.getPort() : defaultPort;
        return new DatabaseEndpoint(uri.getHost(), port);
    }
}
