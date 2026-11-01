package backtest.engine.talib;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * TA-Lib 함수 목록(이름·입력·파라미터·출력).
 *
 * <p>{@code src/main/resources/talib/functions.json} 을 읽는다. 그 파일은
 * {@code tools/talib/gen_registry.py} 가 <b>TA-Lib 자체에서 뽑아</b> 만든 것이라,
 * 인자 이름과 기본값이 파이썬과 어긋날 수 없다. 손으로 고치지 말고 스크립트를 다시 돌릴 것.
 *
 * <p>같은 파일을 프론트엔드 전략 빌더도 {@code /api/talib/functions} 로 받아 쓴다.
 * 목록이 한 군데에서만 관리되므로 UI 와 백엔드가 어긋나지 않는다.
 */
public final class TaRegistry {

    /**
     * @param name           TA-Lib 함수 이름 (예: {@code WILLR})
     * @param group          TA-Lib 원본 그룹명
     * @param groupKo        그룹 한국어 이름
     * @param labelKo        함수 한국어 이름
     * @param inputs         입력 배열 이름 (open/high/low/close/volume), TA-Lib 선언 순서
     * @param params         선택 파라미터, TA-Lib 선언 순서
     * @param outputs        출력 이름 (예: macd, macdsignal, macdhist)
     * @param integerOutput  정수 출력 여부. 참이면 워밍업 구간이 0, 아니면 NaN.
     * @param lookback       기본 파라미터 기준 워밍업 길이
     */
    public record Spec(
            String name,
            String group,
            String groupKo,
            String labelKo,
            List<String> inputs,
            List<Param> params,
            List<String> outputs,
            boolean integerOutput,
            int lookback
    ) {
        public boolean isPattern() {
            return name.startsWith("CDL");
        }
    }

    public record Param(String name, double defaultValue, String type) {
        public boolean isInt() {
            return "int".equals(type);
        }
    }

    private static final Map<String, Spec> BY_NAME = load();
    /** 파일에 적힌 순서(이름순)를 유지한다. UI 선택 목록이 매번 뒤바뀌면 곤란하다. */
    private static final List<Spec> ALL = List.copyOf(BY_NAME.values());

    private TaRegistry() {
    }

    private static Map<String, Spec> load() {
        try (InputStream in = TaRegistry.class.getResourceAsStream("/talib/functions.json")) {
            if (in == null) {
                throw new IllegalStateException(
                        "talib/functions.json 이 없습니다. tools/talib/gen_registry.py 를 실행하세요.");
            }
            ObjectMapper mapper = new ObjectMapper();
            List<Map<String, Object>> raw = mapper.readValue(in, mapper.getTypeFactory()
                    .constructCollectionType(List.class, Map.class));
            Map<String, Spec> map = new LinkedHashMap<>();
            for (Map<String, Object> m : raw) {
                @SuppressWarnings("unchecked")
                List<String> inputs = (List<String>) m.get("inputs");
                @SuppressWarnings("unchecked")
                List<String> outputs = (List<String>) m.get("outputs");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> ps = (List<Map<String, Object>>) m.get("params");
                List<Param> params = ps.stream()
                        .map(p -> new Param((String) p.get("name"),
                                ((Number) p.get("default")).doubleValue(),
                                (String) p.get("type")))
                        .toList();
                Spec spec = new Spec(
                        (String) m.get("name"),
                        (String) m.get("group"),
                        (String) m.get("groupKo"),
                        (String) m.get("labelKo"),
                        List.copyOf(inputs),
                        params,
                        List.copyOf(outputs),
                        Boolean.TRUE.equals(m.get("integerOutput")),
                        ((Number) m.get("lookback")).intValue());
                map.put(spec.name(), spec);
            }
            // Map.copyOf 는 순서를 보장하지 않는다. 파일에 적힌 순서를 그대로 살려야
            // UI 목록이 실행할 때마다 뒤바뀌지 않는다.
            return java.util.Collections.unmodifiableMap(map);
        } catch (IOException e) {
            throw new IllegalStateException("talib/functions.json 을 읽지 못했습니다.", e);
        }
    }

    /** 등록된 함수. 없으면 null. */
    public static Spec find(String name) {
        return name == null ? null : BY_NAME.get(name.trim().toUpperCase());
    }

    public static boolean contains(String name) {
        return find(name) != null;
    }

    /** 전체 목록 (이름순). 전략 빌더 UI 가 이걸 받아 선택지를 만든다. */
    public static List<Spec> all() {
        return ALL;
    }
}
