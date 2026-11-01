package backtest.api.service;

import backtest.builder.RuleCombineMode;
import backtest.builder.RuleDefinition;
import backtest.engine.rule.ConditionOperator;
import backtest.engine.rule.*;
import backtest.engine.talib.TaSeries;
import backtest.rule.*;
import backtest.strategy.MaCrossoverStrategy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * RuleDefinition(JSON) → EntryRule/ExitRule/Filter 변환.
 * Strategy Builder에서 생성한 전략을 ComposedStrategy로 조립할 때 사용.
 */
public final class RuleEngine {

    private RuleEngine() {}

    public static EntryRule buildEntryRule(List<RuleDefinition> rules, RuleCombineMode mode) {
        if (rules == null || rules.isEmpty()) return null;
        List<EntryRule> list = new ArrayList<>();
        List<RuleDefinition> validDefs = new ArrayList<>();
        for (RuleDefinition def : rules) {
            EntryRule r = toEntryRule(def);
            if (r != null) {
                list.add(r);
                validDefs.add(def);
            }
        }
        if (list.isEmpty()) return null;
        if (list.size() == 1) return list.get(0);
        return buildCompositeEntry(list, validDefs, mode);
    }

    private static EntryRule buildCompositeEntry(List<EntryRule> list, List<RuleDefinition> defs, RuleCombineMode defaultMode) {
        EntryRule acc = list.get(0);
        for (int i = 1; i < list.size(); i++) {
            RuleCombineMode m = defs.get(i).combineMode();
            boolean and = (m != null ? m : defaultMode) == RuleCombineMode.AND;
            acc = new CompositeEntryRule(List.of(acc, list.get(i)), and);
        }
        return acc;
    }

    public static ExitRule buildExitRule(List<RuleDefinition> rules, RuleCombineMode mode) {
        if (rules == null || rules.isEmpty()) return null;
        List<ExitRule> list = new ArrayList<>();
        List<RuleDefinition> validDefs = new ArrayList<>();
        for (RuleDefinition def : rules) {
            ExitRule r = toExitRule(def);
            if (r != null) {
                list.add(r);
                validDefs.add(def);
            }
        }
        if (list.isEmpty()) return null;
        if (list.size() == 1) return list.get(0);
        return buildCompositeExit(list, validDefs, mode);
    }

    private static ExitRule buildCompositeExit(List<ExitRule> list, List<RuleDefinition> defs, RuleCombineMode defaultMode) {
        ExitRule acc = list.get(0);
        for (int i = 1; i < list.size(); i++) {
            RuleCombineMode m = defs.get(i).combineMode();
            boolean and = (m != null ? m : defaultMode) == RuleCombineMode.AND;
            acc = and ? new AndExitRule(List.of(acc, list.get(i))) : new OrExitRule(List.of(acc, list.get(i)));
        }
        return acc;
    }

    public static Filter buildFilter(List<RuleDefinition> rules, RuleCombineMode mode) {
        if (rules == null || rules.isEmpty()) return null;
        List<Filter> list = new ArrayList<>();
        List<RuleDefinition> validDefs = new ArrayList<>();
        for (RuleDefinition def : rules) {
            Filter f = toFilter(def);
            if (f != null) {
                list.add(f);
                validDefs.add(def);
            }
        }
        if (list.isEmpty()) return null;
        if (list.size() == 1) return list.get(0);
        return buildCompositeFilter(list, validDefs, mode);
    }

    private static Filter buildCompositeFilter(List<Filter> list, List<RuleDefinition> defs, RuleCombineMode defaultMode) {
        Filter acc = list.get(0);
        for (int i = 1; i < list.size(); i++) {
            RuleCombineMode m = defs.get(i).combineMode();
            boolean and = (m != null ? m : defaultMode) == RuleCombineMode.AND;
            acc = new CompositeFilter(List.of(acc, list.get(i)), and);
        }
        return acc;
    }

    /**
     * 기업가치 지표 여부. 지표 목록은 {@link backtest.engine.data.ValuationLookup} 지원 범위와 맞춘다.
     */
    private static boolean isValuationMetric(String indicator) {
        if (indicator == null) return false;
        return switch (indicator.trim().toUpperCase()) {
            case "PER", "EPS" -> true;
            default -> false;
        };
    }

    private static EntryRule toEntryRule(RuleDefinition def) {
        String ind = def.indicator();
        String cond = def.condition();
        Map<String, Object> p = def.params();
        double val = def.valueOrDefault(0);

        if (ind == null) return null;

        String ma = stringParam(p, "maType");
        int shortP = intParam(p, "shortPeriod", 5);
        int longP = intParam(p, "longPeriod", 20);
        int lookback = intParam(p, "lookbackPeriod", 20);
        int period = intParam(p, "period", 14);
        ConditionOperator op = ConditionOperator.fromString(cond);

        // 기업가치 지표(PER 등)는 주가 연동이라 봉마다 값이 변하므로 진입 타이밍 조건으로 쓴다.
        if (isValuationMetric(ind)) {
            return new ValuationEntryRule(ind.toUpperCase(), op, val);
        }

        // "TALIB:WILLR" 처럼 TA-Lib 함수를 직접 고른 경우. 파이썬으로 그대로 옮겨 적을 수 있다.
        if (TaSeries.isTaLib(ind)) {
            return new GenericIndicatorEntryRule(ind.trim(), p, op, val);
        }

        return switch (ind.toUpperCase()) {
            case "RSI", "RSI_OVERSOLD_REVERSAL" -> {
                double oversold = val > 0 ? val : doubleParam(p, "oversold", 30);
                double overbought = doubleParam(p, "overbought", 70);
                boolean requireRebound = boolParam(p, "requireRebound", true);
                yield new RsiOversoldEntryRule(period, oversold, overbought, requireRebound);
            }
            case "SMA_CROSSOVER", "MA_CROSSOVER" -> new MaCrossoverEntryRule(shortP, longP, maType(p));
            case "EMA_CROSSOVER" -> new MaCrossoverEntryRule(shortP, longP, MaCrossoverStrategy.MaType.EMA);
            case "BREAKOUT", "DONCHIAN_BREAKOUT", "N_DAY_BREAKOUT_20" -> new BreakoutEntryRule(
                    "N_DAY_BREAKOUT_20".equals(ind) ? 20 : lookback,
                    doubleParam(p, "breakoutConfirmPct", 0),
                    boolParam(p, "useCloseOnly", true)
            );
            case "N_DAY_BREAKOUT_55" -> new BreakoutEntryRule(55, doubleParam(p, "breakoutConfirmPct", 0),
                    boolParam(p, "useCloseOnly", true));
            case "RSI_CENTERLINE_CROSS_UP" -> new GenericIndicatorEntryRule("RSI", p, ConditionOperator.CROSSES_ABOVE, 50);
            case "STOCH_OVERSOLD_REBOUND" -> new GenericIndicatorEntryRule("STOCH_K", p, ConditionOperator.CROSSES_ABOVE,
                    doubleParam(p, "oversold", 20));
            case "STOCH_K_CROSSES_ABOVE_D" -> new GenericIndicatorEntryRule("STOCH_K_MINUS_D", p, ConditionOperator.CROSSES_ABOVE, 0);
            case "MACD_CROSSES_ABOVE_SIGNAL" -> new GenericIndicatorEntryRule("MACD_HISTOGRAM", p, ConditionOperator.CROSSES_ABOVE, 0);
            case "MACD_CROSSES_ABOVE_ZERO" -> new GenericIndicatorEntryRule("MACD_LINE", p, ConditionOperator.CROSSES_ABOVE, 0);
            case "CCI_CROSSES_ABOVE_100" -> new GenericIndicatorEntryRule("CCI", p, ConditionOperator.CROSSES_ABOVE, -100);
            case "CCI_CROSSES_ABOVE_ZERO" -> new GenericIndicatorEntryRule("CCI", p, ConditionOperator.CROSSES_ABOVE, 0);
            case "ADX_TREND_STRENGTH" -> new GenericIndicatorEntryRule("ADX", p, ConditionOperator.GT,
                    doubleParam(p, "threshold", 25));
            case "ROC_TURNS_POSITIVE" -> new GenericIndicatorEntryRule("ROC", p, ConditionOperator.CROSSES_ABOVE, 0);
            case "MOMENTUM_ABOVE_THRESHOLD" -> new GenericIndicatorEntryRule("MOMENTUM", p, ConditionOperator.GT,
                    doubleParam(p, "threshold", 0));
            case "PRICE_CROSSES_ABOVE_SMA" -> new GenericIndicatorEntryRule("CLOSE_MINUS_SMA", p, ConditionOperator.CROSSES_ABOVE, 0);
            case "PRICE_CROSSES_ABOVE_EMA" -> new GenericIndicatorEntryRule("CLOSE_MINUS_EMA", p, ConditionOperator.CROSSES_ABOVE, 0);
            case "GOLDEN_CROSS" -> new MaCrossoverEntryRule(50, 200, MaCrossoverStrategy.MaType.SMA);
            case "PRICE_ABOVE_MA_TREND" -> new GenericIndicatorEntryRule("CLOSE_MINUS_SMA", p, ConditionOperator.GT, 0);
            case "OBV_RISING" -> new GenericIndicatorEntryRule("OBV_DELTA", p, ConditionOperator.GT, 0);
            case "BOLLINGER_LOWER_REBOUND" -> new GenericIndicatorEntryRule("CLOSE_MINUS_BB_LOWER", p, ConditionOperator.CROSSES_ABOVE, 0);
            case "BOLLINGER_SQUEEZE_BREAKOUT" -> new GenericIndicatorEntryRule("ATR_RATIO", p, ConditionOperator.GT,
                    doubleParam(p, "expansionRatio", 1.2));
            case "ATR_EXPANSION_BREAKOUT" -> new GenericIndicatorEntryRule("ATR_RATIO", p, ConditionOperator.GT,
                    doubleParam(p, "expansionRatio", 1.2));
            case "VOLUME_SPIKE_BREAKOUT", "VOLUME_SPIKE" -> new VolumeSpikeEntryRule(
                    intParam(p, "lookbackPeriod", 20),
                    doubleParam(p, "minRatio", 1.5)
            );
            case "INSIDE_BAR_BREAKOUT" -> new InsideBarBreakoutEntryRule();
            case "HIGHER_HIGH_BREAKOUT" -> new HigherHighBreakoutEntryRule(intParam(p, "lookbackPeriod", 10));
            case "BB_MEAN_REVERSION" -> new GenericIndicatorEntryRule("CLOSE_MINUS_BB_MIDDLE", p, ConditionOperator.CROSSES_ABOVE, 0);
            case "PRICE_BREAKOUT_ABOVE_HH" -> new BreakoutEntryRule(lookback, 0, true);
            case "EMA_50_200_ALIGN" -> new GenericIndicatorEntryRule("EMA_FAST_MINUS_SLOW", p, ConditionOperator.GT, 0);
            default -> createEntryRuleFallback(ind, p, def.value());
        };
    }

    private static EntryRule createEntryRuleFallback(String ind, Map<String, Object> p, Double value) {
        try {
            return RuleFactory.createEntryRule(ind, withValue(p, value));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ExitRule toExitRule(RuleDefinition def) {
        String ind = def.indicator();
        Map<String, Object> p = def.params();
        double val = def.valueOrDefault(0);

        if (ind == null) return null;

        int shortP = intParam(p, "shortPeriod", 5);
        int longP = intParam(p, "longPeriod", 20);

        // 기업가치 지표 기반 청산 (예: PER >= 40 이면 고평가로 매도)
        if (isValuationMetric(ind)) {
            return new ValuationExitRule(ind.toUpperCase(),
                    ConditionOperator.fromString(def.condition()), val);
        }

        if (TaSeries.isTaLib(ind)) {
            return new GenericIndicatorExitRule(ind.trim(), p,
                    ConditionOperator.fromString(def.condition()), val);
        }

        return switch (ind.toUpperCase()) {
            case "STOP_LOSS" -> new PercentStopLossExitRule(val > 0 ? val : doubleParam(p, "value", 5));
            case "TAKE_PROFIT" -> new PercentTakeProfitExitRule(val > 0 ? val : doubleParam(p, "value", 15));
            case "TRAILING_STOP" -> new TrailingStopExitRule(val > 0 ? val : doubleParam(p, "value", 5));
            case "ATR_TRAILING_STOP" -> new AtrTrailingStopExitRule(
                    intParam(p, "atrPeriod", 14),
                    doubleParam(p, "atrMultiplier", 2.0)
            );
            case "CHANDELIER_EXIT" -> new ChandelierExitRule(
                    intParam(p, "atrPeriod", 14),
                    doubleParam(p, "atrMultiplier", 2.5)
            );
            case "MAX_BARS_HOLDING" -> new MaxBarsHoldingExitRule(intParam(p, "maxBars", 20));
            case "RSI", "RSI_OVERBOUGHT" -> new RsiOverboughtExitRule(
                    intParam(p, "period", 14),
                    val > 0 ? val : doubleParam(p, "overbought", 70)
            );
            case "RSI_DROPS_BELOW" -> new GenericIndicatorExitRule("RSI", p, ConditionOperator.CROSSES_BELOW,
                    doubleParam(p, "threshold", 50));
            case "SMA_CROSSOVER", "MA_CROSSOVER", "MA_CROSS_DOWN" -> new MaCrossoverExitRule(
                    intParam(p, "shortPeriod", 5),
                    intParam(p, "longPeriod", 20),
                    maType(p)
            );
            case "BREAKOUT" -> new BreakoutExitRule(
                    intParam(p, "lookbackPeriod", 20),
                    boolParam(p, "useCloseOnly", true)
            );
            case "ATR_STOP", "ATR_STOP_LOSS" -> new AtrStopLossExitRule(
                    intParam(p, "atrPeriod", 14),
                    doubleParam(p, "atrMultiplier", 2.0)
            );
            case "STOCH_OVERBOUGHT_CROSS" -> new GenericIndicatorExitRule("STOCH_K_MINUS_D", p, ConditionOperator.CROSSES_BELOW, 0);
            case "MACD_BEARISH_CROSS" -> new GenericIndicatorExitRule("MACD_HISTOGRAM", p, ConditionOperator.CROSSES_BELOW, 0);
            case "MACD_BELOW_ZERO" -> new GenericIndicatorExitRule("MACD_LINE", p, ConditionOperator.LT, 0);
            case "PRICE_CLOSES_BELOW_SMA" -> new GenericIndicatorExitRule("CLOSE_MINUS_SMA", p, ConditionOperator.LT, 0);
            case "PRICE_CLOSES_BELOW_EMA" -> new GenericIndicatorExitRule("CLOSE_MINUS_EMA", p, ConditionOperator.LT, 0);
            case "BOLLINGER_UPPER_TOUCH" -> new GenericIndicatorExitRule("CLOSE_MINUS_BB_UPPER", p, ConditionOperator.GTE, 0); // close >= upper
            case "CCI_DROPS_BELOW_100" -> new GenericIndicatorExitRule("CCI", p, ConditionOperator.LT, 100);
            case "CCI_DROPS_BELOW_ZERO" -> new GenericIndicatorExitRule("CCI", p, ConditionOperator.LT, 0);
            case "ADX_WEAK_TREND" -> new GenericIndicatorExitRule("ADX", p, ConditionOperator.LT,
                    doubleParam(p, "threshold", 20));
            case "DONCHIAN_BREAKDOWN" -> new BreakoutExitRule(intParam(p, "lookbackPeriod", 20), boolParam(p, "useCloseOnly", true));
            case "BOLLINGER_MEAN_REVERSION_EXIT" -> new GenericIndicatorExitRule("CLOSE_MINUS_BB_MIDDLE", p, ConditionOperator.CROSSES_BELOW, 0);
            case "EMA_CROSS_DOWN" -> new MaCrossoverExitRule(shortP, longP, MaCrossoverStrategy.MaType.EMA);
            case "PRICE_BELOW_SMA_EXIT" -> new GenericIndicatorExitRule("CLOSE_MINUS_SMA", p, ConditionOperator.LT, 0);
            case "RSI_OVERBOUGHT_EXIT" -> new RsiOverboughtExitRule(intParam(p, "period", 14),
                    doubleParam(p, "overbought", 70));
            case "BREAKOUT_FAILURE" -> new BreakoutExitRule(intParam(p, "lookbackPeriod", 20),
                    boolParam(p, "useCloseOnly", true));
            default -> createExitRuleFallback(ind, p, def.value());
        };
    }

    private static ExitRule createExitRuleFallback(String ind, Map<String, Object> p, Double value) {
        try {
            return RuleFactory.createExitRule(ind, withValue(p, value));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Filter toFilter(RuleDefinition def) {
        String ind = def.indicator();
        Map<String, Object> p = def.params();

        if (ind == null) return null;

        if (TaSeries.isTaLib(ind)) {
            return new GenericIndicatorFilter(ind.trim(), p,
                    ConditionOperator.fromString(def.condition()), def.valueOrDefault(0));
        }

        return switch (ind.toUpperCase()) {
            case "PRICE_ABOVE_SMA", "ABOVE_MA" -> new AboveMaFilter(
                    intParam(p, "period", 200),
                    maType(p)
            );
            case "VOLUME" -> new VolumeFilter(
                    intParam(p, "lookbackPeriod", 20),
                    doubleParam(p, "minRatio", 1.0)
            );
            default -> RuleFactory.createFilter(ind, p);
        };
    }

    private static Map<String, Object> withValue(Map<String, Object> p, Double value) {
        if (value == null) return p;
        var m = new java.util.HashMap<>(p);
        m.put("value", value);
        return m;
    }

    private static MaCrossoverStrategy.MaType maType(Map<String, Object> p) {
        String s = stringParam(p, "maType");
        return "EMA".equalsIgnoreCase(s) ? MaCrossoverStrategy.MaType.EMA : MaCrossoverStrategy.MaType.SMA;
    }

    private static int intParam(Map<String, Object> p, String key, int def) {
        if (p == null) return def;
        Object v = p.get(key);
        if (v == null) return def;
        if (v instanceof Number n) return n.intValue();
        try { return Integer.parseInt(v.toString()); } catch (NumberFormatException e) { return def; }
    }

    private static double doubleParam(Map<String, Object> p, String key, double def) {
        if (p == null) return def;
        Object v = p.get(key);
        if (v == null) return def;
        if (v instanceof Number n) return n.doubleValue();
        try { return Double.parseDouble(v.toString()); } catch (NumberFormatException e) { return def; }
    }

    private static boolean boolParam(Map<String, Object> p, String key, boolean def) {
        if (p == null) return def;
        Object v = p.get(key);
        if (v == null) return def;
        if (v instanceof Boolean b) return b;
        return Boolean.parseBoolean(v.toString());
    }

    private static String stringParam(Map<String, Object> p, String key) {
        if (p == null) return null;
        Object v = p.get(key);
        return v != null ? v.toString().trim() : null;
    }
}
