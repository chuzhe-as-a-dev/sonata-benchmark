package cn.edu.sjtu.se.ipads.sonata.baselines.seata;

import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.apache.seata.rm.datasource.util.XAUtils;
import org.apache.seata.rm.datasource.xa.DataSourceProxyXA;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE;
import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

// The Seata proxies that run each database's XA pool as branches of global transactions, and their transaction managers
@Configuration
public class SeataConfig {

    @Bean
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    public DataSourceProxyXA mysqlSeataDataSource(@Qualifier("mysqlXaDataSource") DataSource dataSource)
            throws SQLException {
        DataSourceProxyXA seataDataSource = new DataSourceProxyXA(dataSource);
        // Druid lazily loads its MySQL XA helper without synchronization, so load it before any concurrent branch
        try (Connection connection = dataSource.getConnection()) {
            // Closing the XA connection would close the pooled physical connection
            XAUtils.createXAConnection(connection.unwrap(Connection.class), seataDataSource);
        }
        return seataDataSource;
    }

    @Bean()
    @ConditionalOnSonataRole(PG_SERVICE)
    public DataSourceProxyXA pgSeataDataSource(@Qualifier("pgXaDataSource") DataSource dataSource) {
        return new DataSourceProxyXA(dataSource);
    }

    @Bean
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    public PlatformTransactionManager mysqlSeataTxManager(@Qualifier("mysqlSeataDataSource") DataSource dataSource) {
        return new JdbcTransactionManager(dataSource);
    }

    @Bean
    @ConditionalOnSonataRole(PG_SERVICE)
    public PlatformTransactionManager pgSeataTxManager(@Qualifier("pgSeataDataSource") DataSource dataSource) {
        return new JdbcTransactionManager(dataSource);
    }
}
