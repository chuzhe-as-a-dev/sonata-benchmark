package cn.edu.sjtu.se.ipads.sonata.role;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.List;
import java.util.Map;

public class SonataRoleEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {
    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        List<SonataRole> roles = Binder.get(environment)
                .bind("sonata.roles", Bindable.listOf(SonataRole.class))
                .orElse(List.of());
        if (roles.isEmpty()) {
            throw new IllegalStateException("sonata.roles must contain at least one Sonata role");
        }
        if (!roles.contains(SonataRole.MYSQL_SERVICE) && !roles.contains(SonataRole.PG_SERVICE)) {
            String dataSourceAutoConfiguration =
                    "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration";
            String existingExclusions = environment.getProperty("spring.autoconfigure.exclude");
            String exclusions = existingExclusions == null || existingExclusions.isBlank()
                    ? dataSourceAutoConfiguration
                    : existingExclusions + "," + dataSourceAutoConfiguration;
            environment.getPropertySources().addFirst(
                    new MapPropertySource("sonataRoleDefaults", Map.of(
                            "spring.autoconfigure.exclude", exclusions)));
        }
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
