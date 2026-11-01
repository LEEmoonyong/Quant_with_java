package backtest.optimization;

import backtest.walkforward.ParameterSet;
import backtest.walkforward.ParamGrid;

import java.util.*;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/**
 * 파라미터 탐색 공간 정의.
 * Grid Search / Random Search 및 제약 조건 지원.
 */
public final class ParamSpace {

    private final ParamGrid paramGrid;
    private final List<ParamDimension<?>> dimensions;
    private final Predicate<ParameterSet> constraint;
    private final RandomGenerator rng;

    private ParamSpace(ParamGrid paramGrid, List<ParamDimension<?>> dimensions,
                       Predicate<ParameterSet> constraint, RandomGenerator rng) {
        this.paramGrid = paramGrid;
        this.dimensions = dimensions != null ? List.copyOf(dimensions) : List.of();
        this.constraint = constraint != null ? constraint : p -> true;
        this.rng = rng != null ? rng : RandomGenerator.getDefault();
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Grid Search: ParamGrid 기반. 모든 조합 생성 후 제약 조건 필터링.
     */
    public List<ParameterSet> generateGrid() {
        if (paramGrid == null) {
            throw new IllegalStateException("ParamGrid가 설정되지 않았습니다. addGrid()로 그리드 축을 추가하세요.");
        }
        return paramGrid.generate().stream()
                .filter(constraint)
                .toList();
    }

    /**
     * Random Search: dimensions 또는 paramGrid에서 nSamples개 무작위 샘플링.
     * dimensions가 있으면 해당 공간에서 샘플링, 없으면 paramGrid 조합에서 무작위 선택.
     */
    public List<ParameterSet> generateRandom(int nSamples) {
        if (!dimensions.isEmpty()) {
            List<ParameterSet> samples = new ArrayList<>();
            for (int i = 0; i < nSamples; i++) {
                ParameterSet p = sampleOne();
                if (constraint.test(p)) {
                    samples.add(p);
                }
            }
            return samples;
        }
        if (paramGrid != null) {
            List<ParameterSet> all = paramGrid.generate().stream().filter(constraint).toList();
            if (all.isEmpty()) return List.of();
            List<ParameterSet> shuffled = new ArrayList<>(all);
            java.util.Collections.shuffle(shuffled, new java.util.Random(rng.nextLong()));
            int take = Math.min(nSamples, shuffled.size());
            return shuffled.subList(0, take);
        }
        throw new IllegalStateException("Random Search를 위해 grid 또는 addIntRange/addDoubleRange/addDiscrete를 사용하세요.");
    }

    private ParameterSet sampleOne() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (ParamDimension<?> d : dimensions) {
            m.put(d.name(), d.sample(rng));
        }
        return ParameterSet.of(m);
    }

    /**
     * 제약 조건 필터. 예: p -> getInt(p,"shortPeriod") < getInt(p,"longPeriod")
     */
    public static int getInt(ParameterSet p, String key, int defaultValue) {
        Object v = p.get(key);
        if (v == null) return defaultValue;
        if (v instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(v.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static double getDouble(ParameterSet p, String key, double defaultValue) {
        Object v = p.get(key);
        if (v == null) return defaultValue;
        if (v instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(v.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    // ---------- ParamDimension ----------

    public sealed interface ParamDimension<T> permits IntRange, DoubleRange, Discrete {
        String name();
        T sample(RandomGenerator rng);
    }

    public record IntRange(String name, int from, int toInclusive) implements ParamDimension<Integer> {
        @Override
        public Integer sample(RandomGenerator rng) {
            return rng.nextInt(from, toInclusive + 1);
        }
    }

    public record DoubleRange(String name, double from, double to) implements ParamDimension<Double> {
        @Override
        public Double sample(RandomGenerator rng) {
            return from + rng.nextDouble() * (to - from);
        }
    }

    public record Discrete(String name, List<Object> values) implements ParamDimension<Object> {
        @Override
        public Object sample(RandomGenerator rng) {
            return values.get(rng.nextInt(values.size()));
        }
    }

    // ---------- Builder ----------

    public static class Builder {
        private ParamGrid paramGrid;
        private final List<ParamDimension<?>> dimensions = new ArrayList<>();
        private Predicate<ParameterSet> constraint;
        private RandomGenerator rng;

        /** Grid Search용: ParamGrid 직접 설정 */
        public Builder grid(ParamGrid grid) {
            this.paramGrid = grid;
            return this;
        }

        /** Random Search용: 정수 구간 */
        public Builder addIntRange(String name, int from, int toInclusive) {
            dimensions.add(new IntRange(name, from, toInclusive));
            return this;
        }

        /** Random Search용: 실수 구간 */
        public Builder addDoubleRange(String name, double from, double to) {
            dimensions.add(new DoubleRange(name, from, to));
            return this;
        }

        /** Random Search용: 이산값 */
        public Builder addDiscrete(String name, Object... values) {
            dimensions.add(new Discrete(name, Arrays.asList(values)));
            return this;
        }

        /** 제약 조건. 예: p -> ParamSpace.getInt(p,"shortPeriod",0) < ParamSpace.getInt(p,"longPeriod",100) */
        public Builder constraint(Predicate<ParameterSet> constraint) {
            this.constraint = constraint;
            return this;
        }

        public Builder random(RandomGenerator rng) {
            this.rng = rng;
            return this;
        }

        public ParamSpace build() {
            return new ParamSpace(paramGrid, dimensions, constraint, rng);
        }
    }
}
