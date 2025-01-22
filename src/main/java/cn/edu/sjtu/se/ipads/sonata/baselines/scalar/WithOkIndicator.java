package cn.edu.sjtu.se.ipads.sonata.baselines.scalar;

import org.springframework.core.ParameterizedTypeReference;

public record WithOkIndicator<T>(T wrapped, boolean ok) {

    public static final ParameterizedTypeReference<WithOkIndicator<Void>> VOID_TYPE_REF = new ParameterizedTypeReference<>() {
    };

    public static <T> WithOkIndicator<T> okWith(T toWrap) {
        return new WithOkIndicator<>(toWrap, true);
    }

    public static <T> WithOkIndicator<T> fail() {
        return new WithOkIndicator<>(null, false);
    }

}
