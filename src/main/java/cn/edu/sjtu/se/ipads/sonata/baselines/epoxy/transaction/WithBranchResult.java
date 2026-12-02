package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.transaction;

import cn.edu.sjtu.se.ipads.sonata.benchmark.base.AttemptOutcome;
import org.springframework.core.ParameterizedTypeReference;

import java.util.List;
import java.util.Map;

public record WithBranchResult<T>(T wrapped, BranchResult branchResult) {
    public static final ParameterizedTypeReference<WithBranchResult<Void>> VOID_TYPE_REF = new ParameterizedTypeReference<>() {
    };

    public record BranchResult(AttemptOutcome outcome, Map<String, List<String>> writtenKeys) {
        // for local colocated branches
        public static final BranchResult EMPTY_RETRYABLE_FAILURE =
                new BranchResult(AttemptOutcome.RETRYABLE_FAILURE, Map.of());
        public static final BranchResult EMPTY_EXPECTED_FAILURE =
                new BranchResult(AttemptOutcome.EXPECTED_FAILURE, Map.of());
        public static final BranchResult EMPTY_SUCCESS = new BranchResult(AttemptOutcome.SUCCESS, Map.of());

        public boolean success() {
            return outcome == AttemptOutcome.SUCCESS;
        }

        public <T> WithBranchResult<T> wrap(T toWrap) {
            return new WithBranchResult<>(toWrap, this);
        }
    }

}
