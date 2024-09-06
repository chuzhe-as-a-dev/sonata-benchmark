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
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

@Component
public class SonataServletContextListener implements ServletContextListener {

    private static final Logger log = LoggerFactory.getLogger(SonataServletContextListener.class);
    private final DataSource pgDataSource;

    public SonataServletContextListener(@Qualifier("pgDataSource") DataSource pgDataSource) {
        this.pgDataSource = pgDataSource;
    }

    public void contextDestroyed(ServletContextEvent event) {
        // Skip when using unmodified seata, proxy getter is private. Need to use reflection since original seata does
        // not have these methods, and compilation will fail otherwise. In that case, helpers do not exist, no action is
        // needed.
        try {
            Method proxyGetter = DataSourceProxyHolder.class.getDeclaredMethod("get", DataSource.class);
            int modifiers = proxyGetter.getModifiers();
            if (Modifier.isPublic(modifiers)) {
                log.info("Releasing all remaining PG helpers...");
                DataSourceProxyXA seataDs = (DataSourceProxyXA) proxyGetter.invoke(null, pgDataSource);
                Method helperReleaser = DataSourceProxyXA.class.getDeclaredMethod("releaseAllHelpers");
                helperReleaser.invoke(seataDs);
            }
        } catch (InvocationTargetException | NoSuchMethodException | IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }
}