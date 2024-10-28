package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction;

import org.springframework.core.ParameterizedTypeReference;

import java.util.List;
import java.util.Map;

public record WithBranchResult<T>(T wrapped, BranchResult branchResult) {
    public static final ParameterizedTypeReference<WithBranchResult<Void>> VOID_TYPE_REF = new ParameterizedTypeReference<>() {
    };

    public record BranchResult(boolean success, Map<String, List<String>> writtenKeys) {
        // for local colocated branches
        public static final BranchResult EMPTY_FAILURE = new BranchResult(false, Map.of());
        public static final BranchResult EMPTY_SUCCESS = new BranchResult(true, Map.of());

        public <T> WithBranchResult<T> wrap(T toWrap) {
            return new WithBranchResult<>(toWrap, this);
        }
    }

}
