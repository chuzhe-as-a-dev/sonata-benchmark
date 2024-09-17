package cn.edu.sjtu.se.ipads.sonata;

import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.helper.SonataProperties;
import com.zaxxer.hikari.HikariDataSource;
import io.seata.rm.datasource.xa.ConnectionProxyXA;
import io.seata.rm.datasource.xa.DataSourceProxyXA;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.SQLException;

@Configuration
@EnableConfigurationProperties({SonataProperties.class, BenchmarkProperties.class})
@EnableTransactionManagement
public class Config {

    private static final Logger log = LoggerFactory.getLogger(Config.class);

    // Override the close method to clean up PG helpers. We do not use ServletContextListener because its hook is called
    // after data source is closed, we cannot get connections to release helpers then.
    static class SonataDataSource extends HikariDataSource {
        @Override
        public void close() {

            // Skip when using unmodified seata, proxy getter is private. Need to use reflection since original seata
            // does not have these methods, and compilation will fail otherwise. In that case, helpers do not exist, no
            // action is needed.
            try {
                Method helperReleaser = ConnectionProxyXA.class.getDeclaredMethod("releaseAllHelpers",
                        Connection.class);
                try (Connection conn = getConnection()) {
                    log.info("Releasing all remaining PG helpers...");
                    helperReleaser.invoke(null, conn);
                }
            } catch (NoSuchMethodException ignored) {
            } catch (SQLException | IllegalAccessException | InvocationTargetException e) {
                throw new RuntimeException(e);
            }

            super.close();
        }
    }

    @Bean
    @Primary
    @ConfigurationProperties("sonata.datasource.mysql")
    public DataSource mysqlDataSource() {
        return DataSourceBuilder.create().type(HikariDataSource.class).build();
    }

    @Bean()
    @ConfigurationProperties("sonata.datasource.pg")
    public DataSource pgDataSource() {
        return DataSourceBuilder.create().type(SonataDataSource.class).build();
    }

    @Bean
    public DataSource mysqlSeataDataSource() {
        return new DataSourceProxyXA(mysqlDataSource());
    }

    @Bean()
    public DataSource pgSeataDataSource() {
        return new DataSourceProxyXA(pgDataSource());
    }

    @Bean
    @Primary
    public PlatformTransactionManager pgTxManager() {
        return new JdbcTransactionManager(pgDataSource());
    }

    @Bean
    public PlatformTransactionManager mysqlSeataTxManager() {
        var manager = new JdbcTransactionManager(mysqlSeataDataSource());
        manager.setDefaultTimeout(5);
        return manager;
    }

    @Bean
    public PlatformTransactionManager pgSeataTxManager() {
        var manager = new JdbcTransactionManager(pgSeataDataSource());
        manager.setDefaultTimeout(5);
        return manager;
    }
}
