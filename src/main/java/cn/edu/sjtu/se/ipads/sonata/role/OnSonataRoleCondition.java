package cn.edu.sjtu.se.ipads.sonata.role;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

final class OnSonataRoleCondition implements Condition {
    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        List<SonataRole> configuredRoles = Binder.get(context.getEnvironment())
                .bind("sonata.roles", Bindable.listOf(SonataRole.class))
                .orElse(List.of());
        EnumSet<SonataRole> roles = configuredRoles.isEmpty()
                ? EnumSet.noneOf(SonataRole.class)
                : EnumSet.copyOf(configuredRoles);

        Map<String, Object> attributes = metadata.getAnnotationAttributes(ConditionalOnSonataRole.class.getName());
        if (attributes == null) {
            return false;
        }
        SonataRole[] requiredRoles = (SonataRole[]) attributes.get("value");
        if ((boolean) attributes.get("matchAll")) {
            return roles.containsAll(List.of(requiredRoles));
        }
        for (SonataRole requiredRole : requiredRoles) {
            if (roles.contains(requiredRole)) {
                return true;
            }
        }
        return false;
    }
}
