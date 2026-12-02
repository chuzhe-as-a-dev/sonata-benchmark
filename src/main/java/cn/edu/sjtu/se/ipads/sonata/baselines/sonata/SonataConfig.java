package cn.edu.sjtu.se.ipads.sonata.baselines.sonata;

import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import org.apache.seata.rm.datasource.xa.DataSourceProxyXA;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

// The cleanup of Sonata's helper transactions on PostgreSQL
@Configuration
public class SonataConfig {

    @Bean
    @ConditionalOnSonataRole(PG_SERVICE)
    @ConditionalOnProperty(
            prefix = "seata.sonata", name = "enable-global-serializability", havingValue = "true")
    public SonataHelperCleanup pgSonataHelperCleanup(@Qualifier("pgDataSource") DataSource dataSource,
            @Qualifier("pgSeataDataSource") DataSourceProxyXA seataDataSource) {
        return new SonataHelperCleanup(dataSource, seataDataSource);
    }
}
