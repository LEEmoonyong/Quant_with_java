package backtest.api.service;

import backtest.builder.StrategyBuilder;
import backtest.builder.UserStrategyDefinition;
import backtest.engine.Strategy;
import backtest.strategy.BreakoutStrategy;
import backtest.strategy.MaCrossoverStrategy;
import backtest.strategy.RsiOversoldStrategy;

import java.util.Map;

/**
 * StrategyParamsDto로부터 Strategy 인스턴스를 생성한다.
 * 단일 전략(MA_CROSSOVER, RSI_OVERSOLD, BREAKOUT)과 Strategy Builder(BUILDER) 지원.
 */
public final class StrategyFactory {

    private StrategyFactory() {
    }

    public static Strategy create(String strategyType, Map<String, Object> params) {
        return create(strategyType, params, null);
    }

    /**
     * @param userStrategyService BUILDER 타입일 때 필수
     */
    public static Strategy create(String strategyType, Map<String, Object> params,
                                 UserStrategyService userStrategyService) {
        if (strategyType == null || strategyType.isBlank()) {
            throw new IllegalArgumentException("strategyType은 필수입니다.");
        }

        return switch (strategyType.toUpperCase()) {
            case "MA_CROSSOVER" -> createMaCrossover(params);
            case "RSI_OVERSOLD" -> createRsiOversold(params);
            case "BREAKOUT" -> createBreakout(params);
            case "BUILDER" -> createBuilder(params, userStrategyService);
            default -> throw new IllegalArgumentException("지원하지 않는 전략: " + strategyType);
        };
    }

    private static Strategy createBuilder(Map<String, Object> params, UserStrategyService svc) {
        if (svc == null) throw new IllegalArgumentException("BUILDER 전략은 UserStrategyService가 필요합니다.");
        String id = params != null && params.get("strategyId") != null
                ? params.get("strategyId").toString()
                : null;
        if (id == null || id.isBlank()) throw new IllegalArgumentException("BUILDER 전략은 strategyId가 필요합니다.");
        UserStrategyDefinition def = svc.getById(id)
                .orElseThrow(() -> new IllegalArgumentException("전략을 찾을 수 없습니다: " + id));
        return StrategyBuilder.fromDefinition(def);
    }

    private static Strategy createMaCrossover(Map<String, Object> params) {
        int shortPeriod = intParam(params, "shortPeriod", 5);
        int longPeriod = intParam(params, "longPeriod", 20);
        double stopLossPct = doubleParam(params, "stopLossPct", 0.05);
        double takeProfitPct = doubleParam(params, "takeProfitPct", 0.15);
        return new MaCrossoverStrategy(shortPeriod, longPeriod, stopLossPct, takeProfitPct);
    }

    private static Strategy createRsiOversold(Map<String, Object> params) {
        double oversold = doubleParam(params, "oversold", 30);
        double overbought = doubleParam(params, "overbought", 70);
        double stopLossPct = doubleParam(params, "stopLossPct", 0.05);
        double takeProfitPct = doubleParam(params, "takeProfitPct", 0.10);
        boolean requireRebound = boolParam(params, "requireRebound", true);
        return new RsiOversoldStrategy(oversold, overbought, stopLossPct, takeProfitPct, requireRebound);
    }

    private static boolean boolParam(Map<String, Object> params, String key, boolean defaultValue) {
        if (params == null) return defaultValue;
        Object v = params.get(key);
        if (v == null) return defaultValue;
        if (v instanceof Boolean b) return b;
        return Boolean.parseBoolean(v.toString());
    }

    private static Strategy createBreakout(Map<String, Object> params) {
        int lookbackPeriod = intParam(params, "lookbackPeriod", 20);
        double stopLossPct = doubleParam(params, "stopLossPct", 0.05);
        double takeProfitPct = doubleParam(params, "takeProfitPct", 0.15);
        return new BreakoutStrategy(lookbackPeriod, stopLossPct, takeProfitPct);
    }

    private static int intParam(Map<String, Object> params, String key, int defaultValue) {
        if (params == null) return defaultValue;
        Object v = params.get(key);
        if (v == null) return defaultValue;
        if (v instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(v.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static double doubleParam(Map<String, Object> params, String key, double defaultValue) {
        if (params == null) return defaultValue;
        Object v = params.get(key);
        if (v == null) return defaultValue;
        if (v instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(v.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
