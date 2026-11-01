package backtest.engine.talib;

import backtest.engine.Bar;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 전략 규칙에서 TA-Lib 함수를 이름으로 불러 쓰기 위한 진입점.
 *
 * <p>규칙 JSON 의 {@code indicator} 필드에 다음 형식으로 적는다.
 * <pre>
 *   TALIB:WILLR                 → talib.WILLR(high, low, close, timeperiod=14)
 *   TALIB:MACD.macdhist         → talib.MACD(close, ...) 의 macdhist 출력
 *   TALIB:CDLENGULFING          → 캔들패턴. 값은 0 / +100 / -100
 * </pre>
 * 파라미터는 규칙의 {@code params} 맵에 <b>TA-Lib 인자 이름 그대로</b> 넣는다
 * ({@code timeperiod}, {@code fastperiod}, {@code matype} ...). 생략하면 TA-Lib 기본값.
 *
 * <p>기존 지표 이름({@code RSI}, {@code ADX} 등)은 예전 계산식을 그대로 쓴다.
 * TA-Lib 값을 원하면 반드시 {@code TALIB:} 를 붙여야 한다 —
 * 접두어가 있어야 예전 백테스트 결과가 바뀌지 않는다.
 */
public final class TaSeries {

    /** 규칙에서 TA-Lib 함수를 가리키는 접두어. */
    public static final String PREFIX = "TALIB:";

    private TaSeries() {
    }

    public static boolean isTaLib(String indicator) {
        return indicator != null && indicator.trim().toUpperCase().startsWith(PREFIX);
    }

    /** {@code TALIB:MACD.macdhist} → 함수명 {@code MACD} */
    public static String functionOf(String indicator) {
        String s = indicator.trim().substring(PREFIX.length());
        int dot = s.indexOf('.');
        return (dot < 0 ? s : s.substring(0, dot)).trim().toUpperCase();
    }

    /** {@code TALIB:MACD.macdhist} → 출력명 {@code macdhist}. 생략되면 첫 출력. */
    public static String outputOf(String indicator) {
        String s = indicator.trim().substring(PREFIX.length());
        int dot = s.indexOf('.');
        return dot < 0 ? null : s.substring(dot + 1).trim();
    }

    // ---------------------------------------------------------------- 캐시

    /**
     * 계산 결과 캐시.
     *
     * <p>지표는 봉마다 조회되지만 계산은 시리즈 전체를 한 번에 한다. 캐시가 없으면
     * 봉 수의 제곱만큼 일하게 된다. 키에 봉 개수와 양 끝 시각을 넣어, 서로 다른 시계열이
     * 우연히 같은 identity hash 를 갖더라도 섞이지 않게 했다.
     */
    private static final int MAX_ENTRIES = 512;
    private static final Map<String, double[]> CACHE = java.util.Collections.synchronizedMap(
            new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, double[]> eldest) {
                    return size() > MAX_ENTRIES;
                }
            });

    private static String cacheKey(List<Bar> bars, String indicator, Map<String, Object> params) {
        StringBuilder sb = new StringBuilder(64);
        sb.append(System.identityHashCode(bars)).append('#').append(bars.size());
        if (!bars.isEmpty()) {
            sb.append('#').append(bars.get(0).timestamp())
              .append('#').append(bars.get(bars.size() - 1).timestamp());
        }
        sb.append('#').append(indicator.trim().toUpperCase());
        TaRegistry.Spec spec = TaRegistry.find(functionOf(indicator));
        if (spec != null) {
            for (TaRegistry.Param p : spec.params()) {
                sb.append('#').append(p.name()).append('=').append(paramValue(params, p));
            }
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- 계산

    /**
     * 지정한 봉 인덱스의 값. 워밍업 구간이거나 계산할 수 없으면 {@code NaN}.
     *
     * <p>캔들패턴은 0 / +100 / -100 을 double 로 돌려준다. 워밍업 구간은 정수 출력이라도
     * NaN 이 아니라 0 이므로, "패턴 없음"과 구분되지 않는다는 점은 TA-Lib 과 같다.
     */
    public static double valueAt(List<Bar> bars, String indicator, Map<String, Object> params, int index) {
        if (bars == null || index < 0 || index >= bars.size()) return Double.NaN;
        double[] series = series(bars, indicator, params);
        if (series == null || index >= series.length) return Double.NaN;
        return series[index];
    }

    /** 시리즈 전체. 알 수 없는 함수면 null. */
    public static double[] series(List<Bar> bars, String indicator, Map<String, Object> params) {
        String func = functionOf(indicator);
        TaRegistry.Spec spec = TaRegistry.find(func);
        if (spec == null) return null;
        return CACHE.computeIfAbsent(cacheKey(bars, indicator, params),
                k -> compute(spec, outputOf(indicator), bars, params));
    }

    private static double paramValue(Map<String, Object> params, TaRegistry.Param p) {
        if (params == null) return p.defaultValue();
        Object v = params.get(p.name());
        if (v == null) return p.defaultValue();
        if (v instanceof Number num) return num.doubleValue();
        try {
            return Double.parseDouble(v.toString());
        } catch (NumberFormatException e) {
            return p.defaultValue();
        }
    }

    private static final Map<String, Method> METHODS = new ConcurrentHashMap<>();

    private static Method method(TaRegistry.Spec spec) {
        return METHODS.computeIfAbsent(spec.name(), name -> {
            int argCount = spec.inputs().size() + spec.params().size();
            for (Method m : Ta.class.getMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == argCount) return m;
            }
            throw new IllegalStateException("Ta." + name + " 메서드를 찾을 수 없습니다.");
        });
    }

    private static double[] compute(TaRegistry.Spec spec, String outputName,
                                    List<Bar> bars, Map<String, Object> params) {
        Method m = method(spec);
        Class<?>[] types = m.getParameterTypes();
        Object[] args = new Object[types.length];

        int i = 0;
        for (String input : spec.inputs()) {
            args[i++] = priceArray(bars, input);
        }
        for (TaRegistry.Param p : spec.params()) {
            double v = paramValue(params, p);
            args[i] = types[i] == int.class ? (Object) (int) v : (Object) v;
            i++;
        }

        Object result;
        try {
            result = m.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(spec.name() + " 계산에 실패했습니다.", e);
        }
        return toDoubles(selectOutput(spec, result, outputName));
    }

    private static Object selectOutput(TaRegistry.Spec spec, Object result, String outputName) {
        if (result instanceof double[] || result instanceof int[]) return result;
        RecordComponent[] comps = result.getClass().getRecordComponents();
        int idx = 0;
        if (outputName != null && !outputName.isBlank()) {
            idx = spec.outputs().indexOf(outputName);
            if (idx < 0) {
                throw new IllegalArgumentException(
                        spec.name() + " 에는 '" + outputName + "' 출력이 없습니다. 가능한 값: " + spec.outputs());
            }
        }
        try {
            return comps[idx].getAccessor().invoke(result);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(spec.name() + " 출력을 읽지 못했습니다.", e);
        }
    }

    private static double[] toDoubles(Object o) {
        if (o instanceof double[] d) return d;
        int[] a = (int[]) o;
        double[] out = new double[a.length];
        for (int i = 0; i < a.length; i++) out[i] = a[i];
        return out;
    }

    private static double[] priceArray(List<Bar> bars, String input) {
        return switch (input) {
            case "open" -> Ta.open(bars);
            case "high" -> Ta.high(bars);
            case "low" -> Ta.low(bars);
            case "close" -> Ta.close(bars);
            case "volume" -> Ta.volume(bars);
            default -> throw new IllegalArgumentException("알 수 없는 입력: " + input);
        };
    }

    /** 테스트용. */
    static void clearCache() {
        CACHE.clear();
    }
}
