package backtest.api.service;

import backtest.engine.rule.*;
import backtest.rule.*;
import backtest.rule.pattern.*;
import backtest.strategy.MaCrossoverStrategy;

import java.util.ArrayList;
import java.util.Map;
import java.util.List;

/**
 * rule type + params로 EntryRule, ExitRule, Filter 인스턴스 생성.
 * StrategyFactory의 COMPOSED 전략 조립 시 사용.
 */
public final class RuleFactory {

    private RuleFactory() {}

    public static EntryRule createEntryRule(String type, Map<String, Object> params) {
        if (type == null || type.isBlank()) return null;
        return switch (type.toUpperCase()) {
            case "BREAKOUT", "DONCHIAN_BREAKOUT", "N_DAY_BREAKOUT_20" -> new BreakoutEntryRule(
                    intParam(params, "lookbackPeriod", 20),
                    doubleParam(params, "breakoutConfirmPct", 0),
                    boolParam(params, "useCloseOnly", true)
            );
            case "MA_CROSSOVER", "SMA_CROSSOVER" -> new MaCrossoverEntryRule(
                    intParam(params, "shortPeriod", 5),
                    intParam(params, "longPeriod", 20),
                    maType(params)
            );
            case "EMA_CROSSOVER" -> new MaCrossoverEntryRule(
                    intParam(params, "shortPeriod", 5),
                    intParam(params, "longPeriod", 20),
                    MaCrossoverStrategy.MaType.EMA
            );
            case "RSI_OVERSOLD", "RSI" -> new RsiOversoldEntryRule(
                    intParam(params, "rsiPeriod", intParam(params, "period", 14)),
                    doubleParam(params, "oversold", 30),
                    doubleParam(params, "overbought", 70),
                    boolParam(params, "requireRebound", true)
            );
            case "GOLDEN_CROSS" -> new MaCrossoverEntryRule(50, 200, MaCrossoverStrategy.MaType.SMA);
            case "INSIDE_BAR_BREAKOUT" -> new InsideBarBreakoutEntryRule();
            case "VOLUME_SPIKE", "VOLUME_SPIKE_BREAKOUT" -> new VolumeSpikeEntryRule(
                    intParam(params, "lookbackPeriod", 20),
                    doubleParam(params, "minRatio", 1.5)
            );
            case "N_DAY_BREAKOUT_55" -> new BreakoutEntryRule(55, doubleParam(params, "breakoutConfirmPct", 0),
                    boolParam(params, "useCloseOnly", true));

            // === 차트 패턴 Entry ===
            case "ASCENDING_TRIANGLE" -> new AscendingTriangleEntryRule(
                    intParam(params, "lookbackBars", 30),
                    intParam(params, "minTouches", 3),
                    doubleParam(params, "flatTolerancePct", 0.5),
                    doubleParam(params, "breakoutConfirmPct", 0.2)
            );
            case "BULL_FLAG" -> new BullFlagEntryRule(
                    doubleParam(params, "poleMinGainPct", 10),
                    intParam(params, "poleMaxBars", 10),
                    intParam(params, "flagMaxBars", 15),
                    doubleParam(params, "flagMaxRetracePct", 38)
            );
            case "BULL_PENNANT" -> new BullPennantEntryRule(
                    doubleParam(params, "poleMinGainPct", 10),
                    intParam(params, "pennantMinBars", 5),
                    intParam(params, "pennantMaxBars", 20),
                    doubleParam(params, "convergenceRatio", 0.5)
            );
            case "CUP_AND_HANDLE" -> new CupAndHandleEntryRule(
                    intParam(params, "cupMinBars", 20),
                    intParam(params, "cupMaxBars", 130),
                    doubleParam(params, "cupDepthMinPct", 12),
                    doubleParam(params, "cupDepthMaxPct", 33),
                    intParam(params, "handleMaxBars", 20),
                    doubleParam(params, "handleMaxDepthPct", 12)
            );
            case "SYMMETRICAL_TRIANGLE_UP" -> new SymmetricalTriangleUpEntryRule(
                    intParam(params, "lookbackBars", 30),
                    intParam(params, "minTouches", 4),
                    doubleParam(params, "convergenceRatio", 0.5),
                    doubleParam(params, "breakoutConfirmPct", 0.3)
            );
            case "DOUBLE_BOTTOM" -> new DoubleBottomEntryRule(
                    intParam(params, "lookbackBars", 60),
                    doubleParam(params, "bottomTolerancePct", 2.0),
                    intParam(params, "minBarsBetween", 10),
                    doubleParam(params, "neckLineBreakConfirm", 0.5)
            );
            case "TRIPLE_BOTTOM" -> new TripleBottomEntryRule(
                    intParam(params, "lookbackBars", 90),
                    doubleParam(params, "bottomTolerancePct", 2.0),
                    intParam(params, "minBarsBetween", 8),
                    doubleParam(params, "neckLineBreakConfirm", 0.5)
            );
            case "FALLING_WEDGE" -> new FallingWedgeEntryRule(
                    intParam(params, "lookbackBars", 30),
                    intParam(params, "minTouches", 4),
                    doubleParam(params, "convergenceRatio", 0.5),
                    doubleParam(params, "breakoutConfirmPct", 0.3)
            );
            case "INVERSE_HEAD_AND_SHOULDERS" -> new InverseHeadAndShouldersEntryRule(
                    intParam(params, "lookbackBars", 80),
                    doubleParam(params, "shoulderTolerancePct", 5.0),
                    doubleParam(params, "headDepthMinPct", 3),
                    doubleParam(params, "neckLineBreakConfirm", 0.5)
            );
            case "ROUNDING_BOTTOM" -> new RoundingBottomEntryRule(
                    intParam(params, "lookbackBars", 60),
                    intParam(params, "curveSmoothBars", 20),
                    doubleParam(params, "maxDeviationPct", 3),
                    doubleParam(params, "breakoutConfirmPct", 0.5)
            );

            default -> throw new IllegalArgumentException("지원하지 않는 EntryRule: " + type);
        };
    }

    public static ExitRule createExitRule(String type, Map<String, Object> params) {
        if (type == null || type.isBlank()) return null;
        return switch (type.toUpperCase()) {
            case "STOP_LOSS" -> new PercentStopLossExitRule(doubleParam(params, "value", 5));
            case "TAKE_PROFIT" -> new PercentTakeProfitExitRule(doubleParam(params, "value", 15));
            case "TRAILING_STOP" -> new TrailingStopExitRule(doubleParam(params, "value", 5));
            case "ATR_TRAILING_STOP" -> new AtrTrailingStopExitRule(
                    intParam(params, "atrPeriod", 14),
                    doubleParam(params, "atrMultiplier", 2.0)
            );
            case "CHANDELIER_EXIT" -> new ChandelierExitRule(
                    intParam(params, "atrPeriod", 14),
                    doubleParam(params, "atrMultiplier", 2.5)
            );
            case "MAX_BARS_HOLDING" -> new MaxBarsHoldingExitRule(intParam(params, "maxBars", 20));
            case "BREAKOUT" -> new BreakoutExitRule(
                    intParam(params, "lookbackPeriod", 20),
                    boolParam(params, "useCloseOnly", true)
            );
            case "MA_CROSSOVER", "SMA_CROSSOVER" -> new MaCrossoverExitRule(
                    intParam(params, "shortPeriod", 5),
                    intParam(params, "longPeriod", 20),
                    maType(params)
            );
            case "RSI_OVERBOUGHT", "RSI" -> new RsiOverboughtExitRule(
                    intParam(params, "rsiPeriod", intParam(params, "period", 14)),
                    doubleParam(params, "overbought", 70)
            );
            case "ATR_STOP_LOSS", "ATR_STOP" -> new AtrStopLossExitRule(
                    intParam(params, "atrPeriod", 14),
                    doubleParam(params, "atrMultiplier", 2.0)
            );

            // === 차트 패턴 Exit ===
            case "DESCENDING_TRIANGLE" -> new DescendingTriangleExitRule(
                    intParam(params, "lookbackBars", 30),
                    intParam(params, "minTouches", 3),
                    doubleParam(params, "flatTolerancePct", 0.5),
                    doubleParam(params, "breakdownConfirmPct", 0.2)
            );
            case "BEAR_FLAG" -> new BearFlagExitRule(
                    doubleParam(params, "poleMinDropPct", 10),
                    intParam(params, "poleMaxBars", 10),
                    intParam(params, "flagMaxBars", 15),
                    doubleParam(params, "flagMaxBouncePct", 38)
            );
            case "BEAR_PENNANT" -> new BearPennantExitRule(
                    doubleParam(params, "poleMinDropPct", 10),
                    intParam(params, "pennantMinBars", 5),
                    intParam(params, "pennantMaxBars", 20),
                    doubleParam(params, "convergenceRatio", 0.5)
            );
            case "RISING_WEDGE" -> new RisingWedgeExitRule(
                    intParam(params, "lookbackBars", 30),
                    intParam(params, "minTouches", 4),
                    doubleParam(params, "convergenceRatio", 0.5),
                    doubleParam(params, "breakdownConfirmPct", 0.3)
            );
            case "BROADENING_TOP" -> new BroadeningTopExitRule(
                    intParam(params, "lookbackBars", 40),
                    intParam(params, "minTouches", 5),
                    doubleParam(params, "expansionRatio", 1.5),
                    doubleParam(params, "breakdownConfirmPct", 0.5)
            );
            case "DOUBLE_TOP" -> new DoubleTopExitRule(
                    intParam(params, "lookbackBars", 60),
                    doubleParam(params, "topTolerancePct", 2.0),
                    intParam(params, "minBarsBetween", 10),
                    doubleParam(params, "neckLineBreakConfirm", 0.5)
            );
            case "TRIPLE_TOP" -> new TripleTopExitRule(
                    intParam(params, "lookbackBars", 90),
                    doubleParam(params, "topTolerancePct", 2.0),
                    intParam(params, "minBarsBetween", 8),
                    doubleParam(params, "neckLineBreakConfirm", 0.5)
            );
            case "HEAD_AND_SHOULDERS" -> new HeadAndShouldersExitRule(
                    intParam(params, "lookbackBars", 80),
                    doubleParam(params, "shoulderTolerancePct", 5.0),
                    doubleParam(params, "headHeightMinPct", 3),
                    doubleParam(params, "neckLineBreakConfirm", 0.5)
            );
            case "ROUNDING_TOP" -> new RoundingTopExitRule(
                    intParam(params, "lookbackBars", 60),
                    intParam(params, "curveSmoothBars", 20),
                    doubleParam(params, "maxDeviationPct", 3),
                    doubleParam(params, "breakdownConfirmPct", 0.5)
            );
            case "DIAMOND_TOP" -> new DiamondTopExitRule(
                    intParam(params, "lookbackBars", 50),
                    intParam(params, "expansionBars", 20),
                    intParam(params, "contractionBars", 20),
                    doubleParam(params, "breakdownConfirmPct", 0.5)
            );

            default -> throw new IllegalArgumentException("지원하지 않는 ExitRule: " + type);
        };
    }

    @SuppressWarnings("unchecked")
    public static Filter createFilter(String type, Map<String, Object> params) {
        if (type == null || type.isBlank()) return null;
        return switch (type.toUpperCase()) {
            case "VOLUME" -> new VolumeFilter(
                    intParam(params, "lookbackPeriod", 20),
                    doubleParam(params, "minRatio", 1.0)
            );
            case "ABOVE_MA" -> new AboveMaFilter(
                    intParam(params, "period", 200),
                    maType(params)
            );
            default -> throw new IllegalArgumentException("지원하지 않는 Filter: " + type);
        };
    }

    @SuppressWarnings("unchecked")
    public static List<Filter> createFilters(List<Map<String, Object>> filterDefs) {
        if (filterDefs == null) return List.of();
        List<Filter> list = new ArrayList<>();
        for (var def : filterDefs) {
            String t = stringParam(def, "type");
            if (t == null) continue;
            Map<String, Object> p = (Map<String, Object>) def.get("params");
            if (p == null) p = def;
            list.add(createFilter(t, p));
        }
        return list;
    }

    private static MaCrossoverStrategy.MaType maType(Map<String, Object> params) {
        String s = stringParam(params, "maType");
        if (s == null) return MaCrossoverStrategy.MaType.SMA;
        return "EMA".equalsIgnoreCase(s) ? MaCrossoverStrategy.MaType.EMA : MaCrossoverStrategy.MaType.SMA;
    }

    private static int intParam(Map<String, Object> params, String key, int defaultValue) {
        if (params == null) return defaultValue;
        Object v = params.get(key);
        if (v == null) return defaultValue;
        if (v instanceof Number n) return n.intValue();
        try { return Integer.parseInt(v.toString()); } catch (NumberFormatException e) { return defaultValue; }
    }

    private static double doubleParam(Map<String, Object> params, String key, double defaultValue) {
        if (params == null) return defaultValue;
        Object v = params.get(key);
        if (v == null) return defaultValue;
        if (v instanceof Number n) return n.doubleValue();
        try { return Double.parseDouble(v.toString()); } catch (NumberFormatException e) { return defaultValue; }
    }

    private static boolean boolParam(Map<String, Object> params, String key, boolean defaultValue) {
        if (params == null) return defaultValue;
        Object v = params.get(key);
        if (v == null) return defaultValue;
        if (v instanceof Boolean b) return b;
        return Boolean.parseBoolean(v.toString());
    }

    private static String stringParam(Map<String, Object> params, String key) {
        if (params == null) return null;
        Object v = params.get(key);
        return v != null ? v.toString().trim() : null;
    }
}
