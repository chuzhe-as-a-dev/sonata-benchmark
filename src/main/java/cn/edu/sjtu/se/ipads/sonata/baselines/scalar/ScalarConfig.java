package cn.edu.sjtu.se.ipads.sonata.baselines.scalar;

import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import com.scalar.db.api.DistributedTransactionManager;
import com.scalar.db.api.TwoPhaseCommitTransactionManager;
import com.scalar.db.service.TransactionFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Properties;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE;
import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

// ScalarDB's factories and transaction managers over each database, from its node-specific properties file
@Configuration
public class ScalarConfig {

    @Bean
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    public Properties mysqlScalarProps(@Value("${sonata.scalar.mysql-config}") Resource config) throws IOException {
        // Docker mounts node-specific ScalarDB properties outside the application JAR. Keep the classpath location as
        // the local-development default, but allow deployments to select the mounted file explicitly.
        Properties dbProps = new Properties();
        try (var input = config.getInputStream()) {
            dbProps.load(input);
        }
        return dbProps;
    }

    @Bean
    @ConditionalOnSonataRole(PG_SERVICE)
    public Properties pgScalarProps(@Value("${sonata.scalar.pg-config}") Resource config) throws IOException {
        // See mysqlScalarProps: Docker supplies this node-specific file at runtime rather than baking it into the JAR.
        Properties dbProps = new Properties();
        try (var input = config.getInputStream()) {
            dbProps.load(input);
        }
        return dbProps;
    }

    @Bean
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    public TransactionFactory mysqlScalarFactory(@Qualifier("mysqlScalarProps") Properties props) {
        return TransactionFactory.create(props);
    }

    @Bean
    @ConditionalOnSonataRole(PG_SERVICE)
    public TransactionFactory pgScalarFactory(@Qualifier("pgScalarProps") Properties props) {
        return TransactionFactory.create(props);
    }

    @Bean
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    public DistributedTransactionManager mysqlScalarManager(
            @Qualifier("mysqlScalarFactory") TransactionFactory factory) {
        return factory.getTransactionManager();
    }

    @Bean
    @ConditionalOnSonataRole(PG_SERVICE)
    public DistributedTransactionManager pgScalarManager(@Qualifier("pgScalarFactory") TransactionFactory factory) {
        return factory.getTransactionManager();
    }

    @Bean
    @ConditionalOnSonataRole(MYSQL_SERVICE)
    public TwoPhaseCommitTransactionManager mysqlScalar2pcManager(
            @Qualifier("mysqlScalarFactory") TransactionFactory factory) {
        return factory.getTwoPhaseCommitTransactionManager();
    }

    @Bean
    @ConditionalOnSonataRole(PG_SERVICE)
    public TwoPhaseCommitTransactionManager pgScalar2pcManager(
            @Qualifier("pgScalarFactory") TransactionFactory factory) {
        return factory.getTwoPhaseCommitTransactionManager();
    }

    @Bean
    @ConditionalOnSonataRole({MYSQL_SERVICE, PG_SERVICE})
    public Path scalarTpccSchemaPath(@Value("${sonata.scalar.tpcc-schema}") Resource schema) throws IOException {
        // ScalarDB's schema loader requires a real Path. Docker copies this static schema out of the JAR at image-build
        // time and configures its file: location; spring-boot:run can continue using the classpath file directly.
        return schema.getFile().toPath();
    }
}
