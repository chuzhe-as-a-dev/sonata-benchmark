package cn.edu.sjtu.se.ipads.sonata;

import io.seata.rm.datasource.xa.DataSourceProxyXA;
import io.seata.spring.annotation.datasource.DataSourceProxyHolder;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.SQLException;

@Component
public class SonataServletContextListener implements ServletContextListener {

    private static final Logger log = LoggerFactory.getLogger(SonataServletContextListener.class);
    private final DataSource pgDataSource;

    public SonataServletContextListener(@Qualifier("pgDataSource") DataSource pgDataSource) {
        this.pgDataSource = pgDataSource;
    }

    public void contextDestroyed(ServletContextEvent event) {
        log.info("Releasing all remaining PG helpers...");
        DataSourceProxyXA seataDs = (DataSourceProxyXA) DataSourceProxyHolder.get(pgDataSource);
        try {
            seataDs.releaseAllHelpers();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }
}