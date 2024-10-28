package cn.edu.sjtu.se.ipads.sonata.baselines.epoxy.dto;

import org.springframework.core.ParameterizedTypeReference;

import java.util.List;
import java.util.Map;

public record WithBranchResult<T>(T wrapped, Result result) {
    public static final ParameterizedTypeReference<WithBranchResult<Void>> voidTypeRef = new ParameterizedTypeReference<>() {
    };

    public record Result(boolean success, Map<String, List<String>> writtenKeys) {
        // for local colocated branches
        public static final Result EMPTY_FAILURE = new Result(false, Map.of());
        public static final Result EMPTY_SUCCESS = new Result(true, Map.of());

        public <T> WithBranchResult<T> wrap(T toWrap) {
            return new WithBranchResult<>(toWrap, this);
        }
    }

}
