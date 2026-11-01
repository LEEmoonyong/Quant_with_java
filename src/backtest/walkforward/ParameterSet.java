package backtest.walkforward;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 전략 파라미터 집합.
 * StrategyFactory.create(strategyType, params.toMap())에 전달 가능.
 */
public final class ParameterSet {

    private final Map<String, Object> params;

    private ParameterSet(Map<String, Object> params) {
        this.params = params == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(params));
    }

    public static ParameterSet of(Map<String, Object> params) {
        return new ParameterSet(params);
    }

    public static ParameterSet of(String k1, Object v1) {
        return of(Map.of(k1, v1));
    }

    public static ParameterSet of(String k1, Object v1, String k2, Object v2) {
        return of(Map.of(k1, v1, k2, v2));
    }

    public static ParameterSet of(String k1, Object v1, String k2, Object v2, String k3, Object v3) {
        return of(Map.of(k1, v1, k2, v2, k3, v3));
    }

    public Map<String, Object> toMap() {
        return params;
    }

    public Object get(String key) {
        return params.get(key);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ParameterSet that = (ParameterSet) o;
        return params.equals(that.params);
    }

    @Override
    public int hashCode() {
        return params.hashCode();
    }

    @Override
    public String toString() {
        return params.toString();
    }
}
