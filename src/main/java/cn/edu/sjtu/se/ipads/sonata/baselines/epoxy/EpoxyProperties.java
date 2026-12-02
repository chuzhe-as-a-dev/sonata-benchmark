package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy;

import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

@Validated
@ConditionalOnSonataRole(PG_SERVICE)
@ConfigurationProperties(prefix = "sonata.epoxy")
public record EpoxyProperties(
        @NotNull Boolean readOnlyOptimized,
        @NotNull Boolean colocatingOnePgBranch) {
}
