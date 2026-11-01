package backtest.walkforward;

import java.util.*;

/**
 * 파라미터 그리드 생성. 후보 조합을 만든다.
 */
public final class ParamGrid {

    private final Map<String, List<Object>> axes;

    private ParamGrid(Map<String, List<Object>> axes) {
        this.axes = Collections.unmodifiableMap(new LinkedHashMap<>(axes));
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * 모든 조합을 생성.
     */
    public List<ParameterSet> generate() {
        if (axes.isEmpty()) return List.of(ParameterSet.of(Map.of()));

        List<String> keys = new ArrayList<>(axes.keySet());
        List<List<Object>> values = keys.stream().map(axes::get).toList();

        return cartesianProduct(values).stream()
                .map(combo -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    for (int i = 0; i < keys.size(); i++) {
                        m.put(keys.get(i), combo.get(i));
                    }
                    return ParameterSet.of(m);
                })
                .toList();
    }

    private static List<List<Object>> cartesianProduct(List<List<Object>> lists) {
        if (lists.isEmpty()) return List.of(List.of());
        List<Object> first = lists.get(0);
        List<List<Object>> rest = cartesianProduct(lists.subList(1, lists.size()));
        List<List<Object>> result = new ArrayList<>();
        for (Object item : first) {
            for (List<Object> r : rest) {
                List<Object> combo = new ArrayList<>();
                combo.add(item);
                combo.addAll(r);
                result.add(combo);
            }
        }
        return result;
    }

    public static class Builder {
        private final Map<String, List<Object>> axes = new LinkedHashMap<>();

        public Builder add(String key, Object... values) {
            axes.put(key, Arrays.asList(values));
            return this;
        }

        public Builder add(String key, List<?> values) {
            axes.put(key, new ArrayList<>(values));
            return this;
        }

        public Builder addIntRange(String key, int from, int toInclusive, int step) {
            List<Object> list = new ArrayList<>();
            for (int i = from; i <= toInclusive; i += step) {
                list.add(i);
            }
            axes.put(key, list);
            return this;
        }

        public Builder addDoubleRange(String key, double from, double to, double step) {
            List<Object> list = new ArrayList<>();
            for (double v = from; v <= to + 1e-9; v += step) {
                list.add(v);
            }
            axes.put(key, list);
            return this;
        }

        public ParamGrid build() {
            return new ParamGrid(axes);
        }
    }
}
