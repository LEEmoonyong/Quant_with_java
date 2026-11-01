package backtest.engine.talib;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * {@link Ta} 가 진짜 TA-Lib 과 같은 값을 내는지 검증한다.
 *
 * <p>기대값은 실제 TA-Lib(파이썬 바인딩)이 만든 것이다. 생성 방법은
 * {@code tools/talib/gen_input.py}, {@code tools/talib/gen_expected.py} 참고.
 * 이 테스트가 통과한다는 것은 <b>같은 입력에 대해 자바와 파이썬이 같은 숫자를 본다</b>는 뜻이다.
 * 그게 이 프로젝트에서 TA-Lib 호환을 유지하는 유일한 근거다.
 *
 * <p>리플렉션으로 이름이 같은 메서드를 찾아 <b>인자를 선언 순서대로</b> 넘기므로,
 * 자바 메서드의 인자 순서가 TA-Lib 과 다르면 이 테스트가 깨진다. 즉 인자 순서도 검증 대상이다.
 */
class TaLibParityTest {

    /** 상대 오차 허용치. 누산 순서 차이로 인한 부동소수점 잡음만 흡수할 정도로 좁게 잡는다. */
    private static final double TOL = 1e-9;

    private record Series(double[] open, double[] high, double[] low, double[] close, double[] volume) {
        double[] byName(String name) {
            return switch (name) {
                case "open" -> open;
                case "high" -> high;
                case "low" -> low;
                case "close" -> close;
                case "volume" -> volume;
                // 단일 시리즈 입력에는 close 를, 2개 시리즈 입력에는 close/high 를 쓴다.
                // gen_expected.py 의 mapping 과 반드시 같아야 한다.
                case "real", "real0", "periods" -> close;
                case "real1" -> high;
                default -> throw new IllegalArgumentException("알 수 없는 입력 이름: " + name);
            };
        }

        int length() {
            return close.length;
        }
    }

    private record Case(String name, List<String> inputs, List<String> params,
                        int outIdx, int lookback, String values) {}

    // ---------------------------------------------------------------- 리소스 로딩

    private static Series loadSeries(String resource) throws IOException {
        List<double[]> rows = new ArrayList<>();
        try (InputStream in = TaLibParityTest.class.getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException("테스트 리소스를 찾을 수 없습니다: " + resource);
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            r.readLine(); // header
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isBlank()) continue;
                String[] p = line.split(",");
                rows.add(new double[]{
                        Double.parseDouble(p[0]), Double.parseDouble(p[1]),
                        Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                        Double.parseDouble(p[4])
                });
            }
        }
        int n = rows.size();
        double[] o = new double[n], h = new double[n], l = new double[n], c = new double[n], v = new double[n];
        for (int i = 0; i < n; i++) {
            o[i] = rows.get(i)[0];
            h[i] = rows.get(i)[1];
            l[i] = rows.get(i)[2];
            c[i] = rows.get(i)[3];
            v[i] = rows.get(i)[4];
        }
        return new Series(o, h, l, c, v);
    }

    private static List<Case> loadCases(String resource) throws IOException {
        List<Case> out = new ArrayList<>();
        try (InputStream in = TaLibParityTest.class.getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException("테스트 리소스를 찾을 수 없습니다: " + resource);
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isBlank()) continue;
                String[] p = line.split("\\|", -1);
                out.add(new Case(
                        p[0],
                        List.of(p[1].split(",")),
                        p[2].isEmpty() ? List.of() : List.of(p[2].split(",")),
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]),
                        p[5]));
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- 호출

    private static Method findMethod(String name, int argCount) {
        Method found = null;
        for (Method m : Ta.class.getMethods()) {
            if (!m.getName().equals(name)) continue;
            if (m.getParameterCount() != argCount) continue;
            if (found != null) {
                throw new IllegalStateException(name + " 메서드가 중복 선언되어 있습니다.");
            }
            found = m;
        }
        return found;
    }

    private static Object invoke(Case c, Series s) throws Exception {
        int argCount = c.inputs().size() + c.params().size();
        Method m = findMethod(c.name(), argCount);
        if (m == null) {
            throw new NoSuchMethodException(
                    "Ta." + c.name() + " (" + argCount + "개 인자) 가 없습니다.");
        }
        Class<?>[] types = m.getParameterTypes();
        Object[] args = new Object[argCount];
        for (int i = 0; i < c.inputs().size(); i++) {
            if (types[i] != double[].class) {
                throw new IllegalStateException(c.name() + ": " + i + "번 인자는 double[] 여야 합니다.");
            }
            args[i] = s.byName(c.inputs().get(i));
        }
        for (int i = 0; i < c.params().size(); i++) {
            int ai = c.inputs().size() + i;
            double v = Double.parseDouble(c.params().get(i));
            if (types[ai] == int.class) args[ai] = (int) v;
            else if (types[ai] == double.class) args[ai] = v;
            else throw new IllegalStateException(
                        c.name() + ": " + ai + "번 인자 타입이 int/double 이 아닙니다: " + types[ai]);
        }
        try {
            return m.invoke(null, args);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException(c.name() + " 호출 실패: " + e.getCause(), e.getCause());
        }
    }

    /** 반환값에서 outIdx 번째 출력 시리즈를 꺼낸다. */
    private static Object output(Object result, int outIdx) throws Exception {
        if (result instanceof double[] || result instanceof int[]) {
            if (outIdx != 0) throw new IllegalStateException("출력이 1개인데 outIdx=" + outIdx);
            return result;
        }
        RecordComponent[] comps = result.getClass().getRecordComponents();
        if (comps == null) throw new IllegalStateException("알 수 없는 반환 타입: " + result.getClass());
        return comps[outIdx].getAccessor().invoke(result);
    }

    // ---------------------------------------------------------------- 비교

    private static String compareReal(double[] actual, String expectedCsv) {
        String[] exp = expectedCsv.split(",");
        if (actual.length != exp.length) {
            return "길이 불일치: 자바 " + actual.length + " vs TA-Lib " + exp.length;
        }
        for (int i = 0; i < exp.length; i++) {
            boolean expNan = "nan".equals(exp[i]);
            double a = actual[i];
            if (expNan != Double.isNaN(a)) {
                return "i=" + i + " 워밍업 구간 불일치: 자바 " + a + " vs TA-Lib " + exp[i];
            }
            if (expNan) continue;
            double e = Double.parseDouble(exp[i]);
            double diff = Math.abs(a - e);
            if (diff > TOL * Math.max(1.0, Math.abs(e))) {
                return "i=" + i + " 값 불일치: 자바 " + a + " vs TA-Lib " + e + " (차이 " + diff + ")";
            }
        }
        return null;
    }

    private static String compareInt(int[] actual, String expectedCsv) {
        String[] exp = expectedCsv.split(",");
        if (actual.length != exp.length) {
            return "길이 불일치: 자바 " + actual.length + " vs TA-Lib " + exp.length;
        }
        for (int i = 0; i < exp.length; i++) {
            int e = Integer.parseInt(exp[i]);
            if (actual[i] != e) {
                return "i=" + i + " 값 불일치: 자바 " + actual[i] + " vs TA-Lib " + e;
            }
        }
        return null;
    }

    /** 캔들패턴 기대값은 "인덱스:값" 희소 표기다. 0 이어야 할 자리도 전부 확인한다. */
    private static String compareSparse(int[] actual, String sparse, int length) {
        if (actual.length != length) {
            return "길이 불일치: 자바 " + actual.length + " vs 입력 " + length;
        }
        Map<Integer, Integer> exp = new HashMap<>();
        if (!sparse.isEmpty()) {
            for (String tok : sparse.split(",")) {
                int colon = tok.indexOf(':');
                exp.put(Integer.parseInt(tok.substring(0, colon)),
                        Integer.parseInt(tok.substring(colon + 1)));
            }
        }
        for (int i = 0; i < length; i++) {
            int e = exp.getOrDefault(i, 0);
            if (actual[i] != e) {
                return "i=" + i + " 값 불일치: 자바 " + actual[i] + " vs TA-Lib " + e;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- 테스트

    @Test
    @DisplayName("비패턴 함수 99종의 값이 TA-Lib 과 일치한다")
    void nonPatternFunctionsMatchTaLib() throws Exception {
        Series s = loadSeries("/talib/input.csv");
        List<Case> cases = loadCases("/talib/expected_functions.txt");
        assertTrue(cases.size() > 200, "기대값 파일이 비어 있습니다. gen_expected.py 를 실행하세요.");
        runAll(cases, s, false);
    }

    @Test
    @DisplayName("캔들패턴 61종의 값이 TA-Lib 과 일치한다")
    void patternsMatchTaLib() throws Exception {
        Series s = loadSeries("/talib/pattern_input.csv");
        List<Case> cases = loadCases("/talib/expected_patterns.txt");
        assertTrue(cases.size() >= 61, "패턴 기대값 파일이 비어 있습니다.");
        runAll(cases, s, true);
    }

    private void runAll(List<Case> cases, Series s, boolean sparse) throws Exception {
        List<String> failures = new ArrayList<>();
        Set<String> missing = new LinkedHashSet<>();
        for (Case c : cases) {
            String label = c.name() + "(" + String.join(",", c.params()) + ")[" + c.outIdx() + "]";
            Object result;
            try {
                result = invoke(c, s);
            } catch (NoSuchMethodException e) {
                missing.add(c.name());
                continue;
            } catch (IllegalStateException e) {
                failures.add(label + " -> " + e.getMessage());
                continue;
            }
            Object out = output(result, c.outIdx());
            String err = (out instanceof double[] d)
                    ? compareReal(d, c.values())
                    : (sparse ? compareSparse((int[]) out, c.values(), s.length())
                              : compareInt((int[]) out, c.values()));
            if (err != null) failures.add(label + " -> " + err);
        }
        if (!missing.isEmpty() || !failures.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            if (!missing.isEmpty()) {
                sb.append("미구현 함수 ").append(missing.size()).append("개: ").append(missing).append('\n');
            }
            if (!failures.isEmpty()) {
                sb.append("값 불일치 ").append(failures.size()).append("건:\n");
                failures.stream().limit(40).forEach(f -> sb.append("  ").append(f).append('\n'));
                if (failures.size() > 40) sb.append("  ... 외 ").append(failures.size() - 40).append("건\n");
            }
            fail(sb.toString());
        }
    }

    @Test
    @DisplayName("Ta.lookback 이 TA-Lib 의 lookback 과 일치한다")
    void lookbacksMatchTaLib() throws Exception {
        List<Case> cases = new ArrayList<>(loadCases("/talib/expected_functions.txt"));
        cases.addAll(loadCases("/talib/expected_patterns.txt"));
        List<String> failures = new ArrayList<>();
        for (Case c : cases) {
            if (c.outIdx() != 0) continue;
            double[] params = c.params().stream().mapToDouble(Double::parseDouble).toArray();
            int actual;
            try {
                actual = Ta.lookback(c.name(), params);
            } catch (RuntimeException e) {
                failures.add(c.name() + Arrays.toString(params) + " -> " + e.getMessage());
                continue;
            }
            if (actual != c.lookback()) {
                failures.add(c.name() + Arrays.toString(params)
                        + " -> 자바 " + actual + " vs TA-Lib " + c.lookback());
            }
        }
        if (!failures.isEmpty()) {
            StringBuilder sb = new StringBuilder("lookback 불일치 " + failures.size() + "건:\n");
            failures.stream().limit(40).forEach(f -> sb.append("  ").append(f).append('\n'));
            fail(sb.toString());
        }
    }
}
