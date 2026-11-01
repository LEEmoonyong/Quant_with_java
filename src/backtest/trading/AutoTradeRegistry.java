package backtest.trading;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 종목별 자동매매 on/off 상태.
 *
 * 중요: 이 스위치를 켠다고 주문이 자동으로 나가지 않는다.
 * 전역 킬 스위치(kis.trading.enabled)와 사용자 승인이 여전히 필요하며,
 * 이 값은 "어떤 종목을 자동매매 대상으로 볼지"를 표시하는 용도다.
 */
@Service
public class AutoTradeRegistry {

    private static final Logger log = LoggerFactory.getLogger(AutoTradeRegistry.class);

    /** symbol -> 활성 여부 */
    private final Map<String, Boolean> enabled = new ConcurrentHashMap<>();
    /** symbol -> 적용할 전략 id (선택) */
    private final Map<String, String> strategyBySymbol = new ConcurrentHashMap<>();

    public boolean isEnabled(String symbol) {
        return symbol != null && Boolean.TRUE.equals(enabled.get(norm(symbol)));
    }

    public void setEnabled(String symbol, boolean on, String strategyId) {
        String s = norm(symbol);
        if (s.isEmpty()) return;
        enabled.put(s, on);
        if (strategyId != null && !strategyId.isBlank()) {
            strategyBySymbol.put(s, strategyId);
        } else if (!on) {
            strategyBySymbol.remove(s);
        }
        log.info("[AutoTrade] {} 자동매매 {}", s, on ? "ON" : "OFF");
    }

    public String strategyOf(String symbol) {
        return strategyBySymbol.get(norm(symbol));
    }

    /** 전체 상태 스냅샷 (symbol -> {enabled, strategyId}) */
    public Map<String, Map<String, Object>> snapshot() {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        Set<String> keys = new java.util.TreeSet<>(enabled.keySet());
        keys.addAll(strategyBySymbol.keySet());
        for (String k : keys) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("enabled", Boolean.TRUE.equals(enabled.get(k)));
            m.put("strategyId", strategyBySymbol.get(k));
            out.put(k, m);
        }
        return out;
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toUpperCase();
    }
}
