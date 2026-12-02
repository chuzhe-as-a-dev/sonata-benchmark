package cn.edu.sjtu.se.ipads.sonata.baselines.sonata;

import cn.edu.sjtu.se.ipads.sonata.role.ConditionalOnSonataRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.MYSQL_SERVICE;
import static cn.edu.sjtu.se.ipads.sonata.role.SonataRole.PG_SERVICE;

@Validated
@ConditionalOnSonataRole({MYSQL_SERVICE, PG_SERVICE})
@ConfigurationProperties(prefix = "seata.sonata")
public record SonataDummyTableProperties(
        @NotBlank String dummyTable,
        @NotNull Integer dummyTableSize) {
}
