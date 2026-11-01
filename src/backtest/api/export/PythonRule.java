package backtest.api.export;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 파이썬 프로그램이 읽는 규칙 JSON 모델.
 *
 * <p>모양은 파이썬 {@code qus.core.strategy.rules} 의 파서가 정한다. 여기서 만든 JSON 을
 * 사용자가 그대로 붙여넣으면, 파이썬이 자기 전략과 <b>대조해서 다르면 거부</b>한다.
 * 그 대조가 성립하려면 키 이름과 구조가 저쪽 파서와 정확히 같아야 한다.
 *
 * <pre>
 * {"entry": [{"left":  {"kind":"indicator","name":"rsi","args":{"period":14}},
 *             "op":    "&lt;",
 *             "right": {"kind":"const","value":30}}],
 *  "exit": []}
 * </pre>
 *
 * <p>한 묶음 안은 전부 <b>AND</b> 다 — 파이썬 쪽에 OR 이 없다.
 */
public final class PythonRule {

    private PythonRule() {
    }

    /** 파이썬이 받는 연산자 6종. */
    public static final String LT = "<";
    public static final String LTE = "<=";
    public static final String GT = ">";
    public static final String GTE = ">=";
    public static final String CROSS_ABOVE = "cross_above";
    public static final String CROSS_BELOW = "cross_below";

    /**
     * 비교 한쪽.
     *
     * <p>{@code offset}(N봉 전)과 {@code mult}(배수)는 <b>{@code args} 가 아니라 최상위 키</b>다.
     * {@code args} 는 종류마다 이름이 정해져 있고 모르는 키를 거부하기 때문에, 공통 속성을
     * 거기 섞으면 파이썬이 받아주지 않는다.
     *
     * <p>null 필드는 직렬화에서 빠진다. {@code const} 는 {@code value} 만, {@code price} 는
     * {@code name} 만 나가는 식이다.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Operand(
            String kind,
            String name,
            Map<String, Object> args,
            Integer offset,
            Number mult,
            Number value
    ) {
        /** {@code kind="price"} — open/high/low/close/volume */
        public static Operand price(String name) {
            return new Operand("price", name, null, null, null, null);
        }

        /** {@code kind="const"} — 정수로 떨어지면 정수로 적는다(사람이 읽기 좋게). */
        public static Operand constant(double value) {
            return new Operand("const", null, null, null, null, number(value));
        }

        /** {@code kind="indicator"} — 파이썬 기본 지표 13종. args 는 <b>전부 채워야</b> 한다. */
        public static Operand indicator(String name, Map<String, Object> args) {
            return new Operand("indicator", name, args, null, null, null);
        }

        /** {@code kind="talib"} — TA-Lib 함수. 다중 출력은 {@code MACD.macdsignal} 처럼 적는다. */
        public static Operand talib(String name, Map<String, Object> args) {
            return new Operand("talib", name, emptyToNull(args), null, null, null);
        }

        /** {@code kind="window"} — 현재 봉을 <b>제외한</b> 직전 N봉의 최고/최저/평균거래량. */
        public static Operand window(String name, int period) {
            return new Operand("window", name, PythonRule.args("period", period), null, null, null);
        }

        /** {@code kind="pattern"} — 차트 패턴 20종. 이름은 소문자 스네이크. */
        public static Operand pattern(String name, Map<String, Object> args) {
            return new Operand("pattern", name, emptyToNull(args), null, null, null);
        }

        /** {@code kind="candle"} — TA-Lib 캔들패턴 61종. 이름은 대문자 그대로. */
        public static Operand candle(String name, Map<String, Object> args) {
            return new Operand("candle", name, emptyToNull(args), null, null, null);
        }

        /** {@code kind="fundamental"} — per/eps. <b>인자를 받지 않는다.</b> */
        public static Operand fundamental(String name) {
            return new Operand("fundamental", name, null, null, null, null);
        }

        /** N봉 전의 값. 0 이면 그대로 둔다(파이썬 기본값이 0이라 적을 필요가 없다). */
        public Operand withOffset(int bars) {
            return bars <= 0 ? this : new Operand(kind, name, args, bars, mult, value);
        }

        /** 계열에 곱할 배수. 1 이면 그대로 둔다. */
        public Operand withMult(double factor) {
            return factor == 1.0 ? this : new Operand(kind, name, args, offset, number(factor), value);
        }
    }

    /** {@code left <op> right} 한 줄. */
    public record Condition(Operand left, String op, Operand right) {
        public static Condition of(Operand left, String op, Operand right) {
            return new Condition(left, op, right);
        }
    }

    /** 클립보드에 복사되는 최상위 객체. */
    public record RuleSet(List<Condition> entry, List<Condition> exit) {
        public RuleSet {
            entry = entry != null ? List.copyOf(entry) : List.of();
            exit = exit != null ? List.copyOf(exit) : List.of();
        }
    }

    // ---------------------------------------------------------------- 헬퍼

    public static Map<String, Object> args(Object... keyValues) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            out.put((String) keyValues[i], keyValues[i + 1]);
        }
        return out;
    }

    private static Map<String, Object> emptyToNull(Map<String, Object> args) {
        return args == null || args.isEmpty() ? null : args;
    }

    /** 정수로 떨어지는 값은 정수로. {@code 14.0} 보다 {@code 14} 가 읽기 쉽다. */
    static Number number(double v) {
        if (v == Math.rint(v) && !Double.isInfinite(v) && Math.abs(v) < Integer.MAX_VALUE) {
            return (int) v;
        }
        return v;
    }
}
