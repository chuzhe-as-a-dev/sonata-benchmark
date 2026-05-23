package cn.edu.sjtu.se.ipads.sonata;

import cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.EpoxyProperties;
import cn.edu.sjtu.se.ipads.sonata.benchmark.BenchmarkProperties;
import cn.edu.sjtu.se.ipads.sonata.helper.HelperProperties;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.service.TransactionFactory;
import com.zaxxer.hikari.HikariDataSource;
import org.apache.seata.rm.datasource.xa.ConnectionProxyXA;
import org.apache.seata.rm.datasource.xa.DataSourceProxyXA;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

@Configuration
@EnableConfigurationProperties({HelperProperties.class, BenchmarkProperties.class, EpoxyProperties.class})
@EnableTransactionManagement
public class Config {

    private static final Logger log = LoggerFactory.getLogger(Config.class);

    /*
    Data sources
     */

    @Bean
    @Primary
    @ConfigurationProperties("sonata.datasource.mysql")
    public DataSourceProperties mysqlProperties() {
        return new DataSourceProperties();
    }

    @Bean
    @ConfigurationProperties("sonata.datasource.pg")
    public DataSourceProperties pgProperties() {
        return new DataSourceProperties();
    }

    @Bean
    @Primary
    @ConfigurationProperties("sonata.datasource.mysql.hikari")
    public DataSource mysqlDataSource(@Qualifier("mysqlProperties") DataSourceProperties dataSourceProperties) {
        return dataSourceProperties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean()
    @ConfigurationProperties("sonata.datasource.pg.hikari")
    public DataSource pgDataSource(@Qualifier("pgProperties") DataSourceProperties dataSourceProperties) {
        return dataSourceProperties.initializeDataSourceBuilder().type(SonataDataSource.class).build();
    }

    @Bean
    public DataSource mysqlSeataDataSource(@Qualifier("mysqlDataSource") DataSource dataSource) {
        return new DataSourceProxyXA(dataSource);
    }

    @Bean()
    public DataSource pgSeataDataSource(@Qualifier("pgDataSource") DataSource dataSource) {
        return new DataSourceProxyXA(dataSource);
    }

    /*
    Transaction managers
     */

    @Bean
    @Primary
    public PlatformTransactionManager mysqlTxManager(@Qualifier("mysqlDataSource") DataSource dataSource) {
        return new JdbcTransactionManager(dataSource);
    }

    @Bean
    public PlatformTransactionManager pgTxManager(@Qualifier("pgDataSource") DataSource dataSource) {
        return new JdbcTransactionManager(dataSource);
    }

    @Bean
    public PlatformTransactionManager mysqlSeataTxManager(@Qualifier("mysqlSeataDataSource") DataSource dataSource) {
        var manager = new JdbcTransactionManager(dataSource);

        // This timeout is set slightly larger than DB lock-wait timeout, so that the server side is unlikely to
        // actively cancel outstanding statements. This avoids triggering MySQL QueryTimeoutException exception, which
        // would cause spring to early close the connection when handling this exception, and consequently later
        // rollback would fail as connection is already closed. Though this behavior ultimately does not affect
        // correctness, as the QueryTimeoutException exception is re-thrown and caught by us, the rollback failure error
        // message is nevertheless annoying. Therefore, we try to avoid this from happening.
        // This timeout is also set smaller than global transaction timeout, in hope to not trigger that code path.
        manager.setDefaultTimeout(8);
        return manager;
    }

    @Bean
    public PlatformTransactionManager pgSeataTxManager(@Qualifier("pgSeataDataSource") DataSource dataSource) {
        var manager = new JdbcTransactionManager(dataSource);
        manager.setDefaultTimeout(5);
        return manager;
    }

    @Bean
    public Properties mysqlScalarProps(ResourceLoader resourceLoader) throws IOException {
        Properties dbProps = new Properties();
        dbProps.load(resourceLoader.getResource("classpath:scalar-mysql.properties").getInputStream());
        return dbProps;
    }

    @Bean
    public Properties pgScalarProps(ResourceLoader resourceLoader) throws IOException {
        Properties dbProps = new Properties();
        dbProps.load(resourceLoader.getResource("classpath:scalar-pg.properties").getInputStream());
        return dbProps;
    }

    @Bean
    public TransactionFactory mysqlScalarFactory(@Qualifier("mysqlScalarProps") Properties props) {
        return TransactionFactory.create(props);
    }

    @Bean
    public TransactionFactory pgScalarFactory(@Qualifier("pgScalarProps") Properties props) {
        return TransactionFactory.create(props);
    }

    @Bean
    public DistributedTransactionManager mysqlScalarManager(
            @Qualifier("mysqlScalarFactory") TransactionFactory factory) {
        return factory.getTransactionManager();
    }

    @Bean
    public DistributedTransactionManager pgScalarManager(@Qualifier("pgScalarFactory") TransactionFactory factory) {
        return factory.getTransactionManager();
    }

    @Bean
    public TwoPhaseCommitTransactionManager mysqlScalar2pcManager(
            @Qualifier("mysqlScalarFactory") TransactionFactory factory) {
        return factory.getTwoPhaseCommitTransactionManager();
    }

    @Bean
    public TwoPhaseCommitTransactionManager pgScalar2pcManager(
            @Qualifier("pgScalarFactory") TransactionFactory factory) {
        return factory.getTwoPhaseCommitTransactionManager();
    }

    @Bean
    public Path scalarTpccSchemaPath(ResourceLoader resourceLoader) throws IOException {
        return resourceLoader.getResource("classpath:scalar-tpcc-schema.json").getFile().toPath();
    }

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
}
