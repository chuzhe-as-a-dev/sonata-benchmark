package cn.edu.sjtu.se.ipads.sonata.role;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "sonata.membership")
public record MembershipProperties(
        @NotNull @Valid Member mysqlService,
        @NotNull @Valid Member pgService) {

    public record Member(@NotBlank String host) {
    }

    public Member of(SonataRole service) {
        return switch (service) {
            case MYSQL_SERVICE -> mysqlService;
            case PG_SERVICE -> pgService;
            case LOAD_GENERATOR -> throw new IllegalArgumentException("The load generator is not a database service");
        };
    }
}
