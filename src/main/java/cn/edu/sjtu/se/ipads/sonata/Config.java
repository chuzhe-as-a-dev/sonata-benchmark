package cn.edu.sjtu.se.ipads.sonata;

import cn.edu.sjtu.se.ipads.sonata.benchmark.helper.CcProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import jakarta.servlet.ServletContextListener;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;

@Configuration
@EnableConfigurationProperties({CcProperties.class, BenchmarkProperties.class})
@EnableTransactionManagement
public class Config {

    @Bean
    @Primary
    @ConfigurationProperties("sonata.datasource.mysql")
    public DataSource mysqlDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean
    @ConfigurationProperties("sonata.datasource.pg")
    public DataSource pgDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean
    @Primary
    public PlatformTransactionManager mysqlTxManager() {
        return new JdbcTransactionManager(mysqlDataSource());
    }

    @Bean
    public PlatformTransactionManager pgTxManager() {
        return new JdbcTransactionManager(pgDataSource());
    }

    // For pg helper release on exit
    @Bean
    ServletListenerRegistrationBean<ServletContextListener> servletListener(
            SonataServletContextListener sonataServletContextListener) {
        ServletListenerRegistrationBean<ServletContextListener> srb = new ServletListenerRegistrationBean<>();
        srb.setListener(sonataServletContextListener);
        return srb;
    }
}
