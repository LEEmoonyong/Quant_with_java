package backtest.api.controller;

import backtest.engine.talib.Ta;
import backtest.engine.talib.TaRegistry;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * TA-Lib 함수 목록 API. 전략 빌더(위저드)가 선택지를 만들 때 쓴다.
 *
 * <p>목록을 프론트에 하드코딩하지 않는 이유는, 여기서 고를 수 있는 지표와 파이썬이 쓸 수 있는
 * 지표가 어긋나면 안 되기 때문이다. 목록의 원본은 TA-Lib 자체다
 * ({@code tools/talib/gen_registry.py} 로 생성).
 */
@RestController
@RequestMapping("/api/talib")
public class TaLibController {

    /**
     * GET /api/talib/functions
     *
     * @param group 특정 그룹만 (예: {@code Pattern Recognition}). 생략하면 전체 160개.
     */
    @GetMapping("/functions")
    public ResponseEntity<List<TaRegistry.Spec>> functions(@RequestParam(required = false) String group) {
        List<TaRegistry.Spec> all = TaRegistry.all();
        if (group != null && !group.isBlank()) {
            all = all.stream().filter(s -> s.group().equalsIgnoreCase(group)).toList();
        }
        return ResponseEntity.ok(all);
    }

    /**
     * GET /api/talib/lookback/{name}?timeperiod=14
     *
     * <p>파라미터를 반영한 워밍업 길이. 파이썬 쪽 {@code Function(name).lookback} 과 같은 값이라,
     * "이 전략은 앞 N 봉을 버려야 한다"를 양쪽에서 똑같이 계산할 수 있다.
     */
    @GetMapping("/lookback/{name}")
    public ResponseEntity<Map<String, Object>> lookback(@PathVariable String name,
                                                        @RequestParam Map<String, String> query) {
        TaRegistry.Spec spec = TaRegistry.find(name);
        if (spec == null) {
            return ResponseEntity.notFound().build();
        }
        double[] args = new double[spec.params().size()];
        for (int i = 0; i < args.length; i++) {
            TaRegistry.Param p = spec.params().get(i);
            String raw = query.get(p.name());
            double v = p.defaultValue();
            if (raw != null && !raw.isBlank()) {
                try {
                    v = Double.parseDouble(raw.trim());
                } catch (NumberFormatException ignored) {
                    // 잘못된 값은 기본값으로 둔다 — lookback 조회는 조회일 뿐이라 실패시키지 않는다.
                }
            }
            args[i] = v;
        }
        return ResponseEntity.ok(Map.of(
                "name", spec.name(),
                "lookback", Ta.lookback(spec.name(), args)));
    }
}
