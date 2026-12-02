package cn.edu.sjtu.se.ipads.sonata;

import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE;
import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

// The Hikari pools of each database and the local transaction managers over its plain pool
@Configuration
@EnableTransactionManagement
public class DataSourceConfig {

    @Bean
    @Primary
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    @ConfigurationProperties("sonata.datasource.mysql")
    public DataSourceProperties mysqlProperties() {
        return new DataSourceProperties();
    }

    @Bean
    @ConditionalOnSonataRole(PG_SERVICE)
    @ConfigurationProperties("sonata.datasource.pg")
    public DataSourceProperties pgProperties() {
        return new DataSourceProperties();
    }

    @Bean
    @Primary
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    @ConfigurationProperties("sonata.datasource.mysql.hikari")
    public DataSource mysqlDataSource(@Qualifier("mysqlProperties") DataSourceProperties dataSourceProperties) {
        return dataSourceProperties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean()
    @ConditionalOnSonataRole(PG_SERVICE)
    @ConfigurationProperties("sonata.datasource.pg.hikari")
    public DataSource pgDataSource(@Qualifier("pgProperties") DataSourceProperties dataSourceProperties) {
        return dataSourceProperties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    // The XA branches' pool, SERIALIZABLE by default so that their transactions set no isolation level
    @Bean
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    @ConfigurationProperties("sonata.datasource.mysql.xa-hikari")
    public DataSource mysqlXaDataSource(@Qualifier("mysqlProperties") DataSourceProperties dataSourceProperties) {
        HikariDataSource dataSource = dataSourceProperties.initializeDataSourceBuilder().type(HikariDataSource.class)
                .build();
        dataSource.setTransactionIsolation("TRANSACTION_SERIALIZABLE");
        return dataSource;
    }

    @Bean
    @ConditionalOnSonataRole(PG_SERVICE)
    @ConfigurationProperties("sonata.datasource.pg.xa-hikari")
    public DataSource pgXaDataSource(@Qualifier("pgProperties") DataSourceProperties dataSourceProperties) {
        HikariDataSource dataSource = dataSourceProperties.initializeDataSourceBuilder().type(HikariDataSource.class)
                .build();
        dataSource.setTransactionIsolation("TRANSACTION_SERIALIZABLE");
        return dataSource;
    }

    @Bean
    @Primary
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    public PlatformTransactionManager mysqlTxManager(@Qualifier("mysqlDataSource") DataSource dataSource) {
        return new JdbcTransactionManager(dataSource);
    }

    @Bean
    @ConditionalOnSonataRole(PG_SERVICE)
    public PlatformTransactionManager pgTxManager(@Qualifier("pgDataSource") DataSource dataSource) {
        return new JdbcTransactionManager(dataSource);
    }
}
