package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Setter
@Getter
@ConfigurationProperties(prefix = "sonata.epoxy")
public class EpoxyProperties {
    private boolean readOnlyOptimized;
    private boolean colocatingOnePgBranch;
}
