package backtest.api.export;

import backtest.api.export.PythonRule.Condition;
import backtest.api.export.PythonRule.Operand;
import backtest.builder.RuleCombineMode;
import backtest.builder.RuleDefinition;
import backtest.builder.RuleGroup;
import backtest.builder.UserStrategyDefinition;
import backtest.engine.talib.TaRegistry;
import backtest.engine.talib.TaSeries;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 자바 전략의 진입/청산 규칙을 <b>파이썬 규칙 JSON</b> 으로 옮긴다.
 *
 * <p><b>왜 있나</b> — 전략은 여기서 고르고 사용자가 파이썬에 손으로 다시 만든다. 그 "다시
 * 만든 것"이 같은지 아무도 확인하지 않았다. 임계값 하나(30 → 70)가 뒤집혀도 여기 성적이
 * "자바 검증됨"으로 붙어 자동매매 게이트를 통과했다. 기계가 읽을 수 있게 내보내면
 * 파이썬이 대조해서 다르면 거부한다.
 *
 * <p><b>기준은 자바가 실제로 계산한 것</b>이다. 대조표(`docs/JAVA_RULE_PARITY.md`)와
 * 자바 {@code RuleEngine} 이 어긋나는 자리에서는 <b>RuleEngine</b> 을 따랐다.
 * 자바가 실행하지 않은 조건을 내보내면 "대조됨"이 뜨면서 실제로는 다른 전략이 되는데,
 * 그게 바로 이 기능이 막으려는 상황이기 때문이다. 어긋나는 목록은
 * {@code docs/PYTHON_RULE_EXPORT.md} 에 적어 두었다.
 *
 * <p><b>못 옮기면 조용히 빼지 않고 거부</b>한다({@link CannotExport}). 조용히 빠지면
 * 파이썬 대조는 통과하는데 전략은 달라진다.
 */
public final class PythonRuleExporter {

    private PythonRuleExporter() {
    }

    /**
     * 파이썬에서는 규칙이 아니라 <b>티커 설정</b>인 청산들.
     *
     * <p>규칙 JSON 에 넣으면 파이썬이 "모르는 지표"로 거부한다. 대신 화면에 따로 보여 주어
     * 사용자가 티커 설정에 옮겨 적게 한다.
     *
     * @param javaRule      자바 규칙 id
     * @param pythonSetting 파이썬 {@code TickerConfig.exit} 의 키
     * @param value         그 값
     * @param note          단위 등 주의사항. 없으면 null
     */
    public record ProtectiveExit(String javaRule, String pythonSetting, Number value, String note) {}

    /**
     * @param rules            클립보드에 복사할 {@code {entry, exit}}
     * @param protectiveExits  규칙이 아닌 청산 설정들
     * @param notes            사용자가 알아야 할 것들 (필터 합침, 유니버스 조건 등)
     */
    public record Result(PythonRule.RuleSet rules, List<ProtectiveExit> protectiveExits, List<String> notes) {}

    /** 옮길 수 없는 규칙이 있을 때. 복사를 거부하고 이유를 사용자에게 보여 준다. */
    public static class CannotExport extends RuntimeException {
        private final List<String> reasons;

        public CannotExport(List<String> reasons) {
            super(String.join(" / ", reasons));
            this.reasons = List.copyOf(reasons);
        }

        public List<String> reasons() {
            return reasons;
        }
    }

    /** 자바에서 진입 신호로 쓰는 차트 패턴 (강세). 성립하면 +100 이라 {@code > 0} 으로 본다. */
    private static final Set<String> BULLISH_PATTERNS = Set.of(
            "ASCENDING_TRIANGLE", "BULL_FLAG", "BULL_PENNANT", "CUP_AND_HANDLE",
            "SYMMETRICAL_TRIANGLE_UP", "DOUBLE_BOTTOM", "TRIPLE_BOTTOM", "FALLING_WEDGE",
            "INVERSE_HEAD_AND_SHOULDERS", "ROUNDING_BOTTOM");

    /** 자바에서 청산 신호로 쓰는 차트 패턴 (약세). 성립하면 -100 이라 {@code < 0} 으로 본다. */
    private static final Set<String> BEARISH_PATTERNS = Set.of(
            "DESCENDING_TRIANGLE", "BEAR_FLAG", "BEAR_PENNANT", "RISING_WEDGE", "BROADENING_TOP",
            "DOUBLE_TOP", "TRIPLE_TOP", "HEAD_AND_SHOULDERS", "ROUNDING_TOP", "DIAMOND_TOP");

    // ================================================================ 진입점

    public static Result export(UserStrategyDefinition def) {
        List<String> reasons = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        List<ProtectiveExit> protective = new ArrayList<>();

        List<Condition> entry = collect(
                rulesOf(def.hasEntryRuleGroups() ? def.entryRuleGroups() : null, def.entryRules(),
                        def.entryCombine(), "진입", reasons),
                r -> toEntry(r, reasons), reasons);

        // 자바 필터는 진입을 막는 조건이다(allow() 가 false면 진입 신호가 무시된다).
        // 파이썬 진입 묶음은 전부 AND 라, 필터를 그 뒤에 붙이면 뜻이 똑같다.
        List<RuleDefinition> filters = def.filters();
        if (!filters.isEmpty()) {
            if (def.filterCombine() == RuleCombineMode.OR && filters.size() > 1) {
                reasons.add("필터가 OR 로 묶여 있다 — 파이썬 규칙에는 OR 이 없다.");
            }
            entry.addAll(collect(filters, r -> toFilter(r, reasons), reasons));
            notes.add("필터 " + filters.size() + "개를 진입 조건에 AND 로 합쳤다 "
                    + "(자바에서도 필터는 진입을 막는 조건이라 뜻이 같다).");
        }

        List<RuleDefinition> exitRules = rulesOf(
                def.hasExitRuleGroups() ? def.exitRuleGroups() : null, def.exitRules(),
                def.exitCombine(), "청산", reasons);

        List<RuleDefinition> exitAfterProtective = new ArrayList<>();
        for (RuleDefinition r : exitRules) {
            ProtectiveExit pe = toProtectiveExit(r);
            if (pe != null) {
                protective.add(pe);
                ProtectiveExit extra = secondProtectiveExit(r);
                if (extra != null) protective.add(extra);
            } else {
                exitAfterProtective.add(r);
            }
        }
        // 보호 청산을 빼고 나서 다시 본다 — 규칙이 하나만 남으면 OR 인지 따질 필요가 없다.
        requireAnd(exitAfterProtective, def.exitCombine(), "청산", reasons);
        List<Condition> exit = collect(exitAfterProtective, r -> toExit(r, reasons), reasons);

        // 전략 수준 손절/익절(riskManagement 이전 형식)도 티커 설정으로 옮겨야 한다.
        addIfPositive(protective, "stopLossPct", "stop_pct", def.stopLossPct());
        addIfPositive(protective, "takeProfitPct", "take_profit_pct", def.takeProfitPct());
        addIfPositive(protective, "trailingStopPct", "trailing_pct", def.trailingStopPct());

        if (!def.valuationFilters().isEmpty() || def.hasValuationStrategyGroups()) {
            notes.add("기업가치 조건(유니버스 선별)은 규칙 JSON 에 들어가지 않는다 — "
                    + "봉마다 판정하는 규칙이 아니라 종목을 고르는 기준이라서다. "
                    + "파이썬에서는 대상 종목 목록으로 옮겨야 한다.");
        }

        if (!reasons.isEmpty()) throw new CannotExport(reasons);
        return new Result(new PythonRule.RuleSet(entry, exit), protective, notes);
    }

    // ================================================================ 묶음 풀기

    /** 그룹이 있으면 그룹에서, 없으면 평면 목록에서 규칙을 꺼낸다. OR 이면 거부한다. */
    private static List<RuleDefinition> rulesOf(List<RuleGroup> groups, List<RuleDefinition> flat,
                                                RuleCombineMode combine, String side, List<String> reasons) {
        if (groups != null && !groups.isEmpty()) {
            List<RuleGroup> enabled = groups.stream().filter(RuleGroup::isEnabled).toList();
            if (enabled.size() > 1) {
                reasons.add(side + " 규칙 그룹이 " + enabled.size() + "개다 — 그룹 간은 OR 인데 "
                        + "파이썬 규칙에는 OR 이 없다. 그룹을 하나로 합쳐야 옮길 수 있다.");
                return List.of();
            }
            return enabled.isEmpty() ? List.of() : enabled.get(0).conditions();
        }
        requireAnd(flat, combine, side, reasons);
        return flat;
    }

    /** 두 개 이상이 OR 로 묶여 있으면 거부. 파이썬 규칙 묶음은 전부 AND 다. */
    private static void requireAnd(List<RuleDefinition> rules, RuleCombineMode defaultMode,
                                   String side, List<String> reasons) {
        if (rules.size() < 2) return;
        for (int i = 1; i < rules.size(); i++) {
            RuleCombineMode m = rules.get(i).combineMode();
            RuleCombineMode effective = m != null ? m : defaultMode;
            if (effective != RuleCombineMode.AND) {
                reasons.add(side + " 규칙이 OR 로 묶여 있다 — 파이썬 규칙에는 OR 이 없다. "
                        + "AND 로 바꾸거나 전략을 나눠야 옮길 수 있다.");
                return;
            }
        }
    }

    private interface RuleMapper {
        List<Condition> apply(RuleDefinition rule);
    }

    private static List<Condition> collect(List<RuleDefinition> rules, RuleMapper mapper, List<String> reasons) {
        List<Condition> out = new ArrayList<>();
        for (RuleDefinition r : rules) {
            if (r == null || r.indicator() == null || r.indicator().isBlank()) continue;
            List<Condition> mapped = mapper.apply(r);
            if (mapped == null) {
                reasons.add("옮길 수 없는 규칙이다: " + r.indicator());
                continue;
            }
            out.addAll(mapped);
        }
        return out;
    }

    // ================================================================ 진입 규칙

    private static List<Condition> toEntry(RuleDefinition r, List<String> reasons) {
        String ind = r.indicator().trim();
        Map<String, Object> p = r.params();
        double val = r.valueOrDefault(0);
        String key = ind.toUpperCase(Locale.ROOT);

        List<Condition> shared = toShared(ind, key, r, reasons, true);
        if (shared != null) return shared;

        String ma = maName(p);
        int shortP = intParam(p, "shortPeriod", 5);
        int longP = intParam(p, "longPeriod", 20);
        int lookback = intParam(p, "lookbackPeriod", 20);
        int period = intParam(p, "period", 14);

        return switch (key) {
            case "RSI", "RSI_OVERSOLD", "RSI_OVERSOLD_REVERSAL" -> rsiOversold(p, val, period, reasons);
            case "SMA_CROSSOVER", "MA_CROSSOVER" -> one(
                    movingAverage(ma, shortP, reasons), PythonRule.CROSS_ABOVE,
                    movingAverage(ma, longP, reasons));
            case "EMA_CROSSOVER" -> one(
                    movingAverage("ema", shortP, reasons), PythonRule.CROSS_ABOVE,
                    movingAverage("ema", longP, reasons));
            case "GOLDEN_CROSS" -> one(
                    movingAverage("sma", 50, reasons), PythonRule.CROSS_ABOVE,
                    movingAverage("sma", 200, reasons));
            case "EMA_50_200_ALIGN" -> one(
                    movingAverage("ema", intParam(p, "shortPeriod", 50), reasons), PythonRule.GT,
                    movingAverage("ema", intParam(p, "longPeriod", 200), reasons));
            case "PRICE_CROSSES_ABOVE_SMA" -> one(
                    Operand.price("close"), PythonRule.CROSS_ABOVE, movingAverage("sma", period, reasons));
            case "PRICE_CROSSES_ABOVE_EMA" -> one(
                    Operand.price("close"), PythonRule.CROSS_ABOVE, movingAverage("ema", period, reasons));
            case "PRICE_ABOVE_MA_TREND" -> one(
                    Operand.price("close"), PythonRule.GT, movingAverage("sma", period, reasons));
            case "BREAKOUT", "DONCHIAN_BREAKOUT", "N_DAY_BREAKOUT_20" -> breakout(
                    "N_DAY_BREAKOUT_20".equals(key) ? 20 : lookback,
                    doubleParam(p, "breakoutConfirmPct", 0),
                    boolParam(p, "useCloseOnly", true), reasons);
            case "N_DAY_BREAKOUT_55" -> breakout(55, doubleParam(p, "breakoutConfirmPct", 0),
                    boolParam(p, "useCloseOnly", true), reasons);
            case "PRICE_BREAKOUT_ABOVE_HH" -> breakout(lookback, 0, true, reasons);
            case "RSI_CENTERLINE_CROSS_UP" -> one(
                    rsi(period, reasons), PythonRule.CROSS_ABOVE, Operand.constant(50));
            case "STOCH_OVERSOLD_REBOUND" -> one(
                    stoch("stoch.k", p, reasons), PythonRule.CROSS_ABOVE,
                    Operand.constant(doubleParam(p, "oversold", 20)));
            case "STOCH_K_CROSSES_ABOVE_D" -> one(
                    stoch("stoch.k", p, reasons), PythonRule.CROSS_ABOVE, stoch("stoch.d", p, reasons));
            case "MACD_CROSSES_ABOVE_SIGNAL" -> one(
                    macd("macd.line", p, reasons), PythonRule.CROSS_ABOVE, macd("macd.signal", p, reasons));
            case "MACD_CROSSES_ABOVE_ZERO" -> one(
                    macd("macd.line", p, reasons), PythonRule.CROSS_ABOVE, Operand.constant(0));
            // ★ 이름은 100 인데 자바가 넘기는 기준값은 -100 이다. 이름만 보고 적으면 다른 전략이 된다.
            case "CCI_CROSSES_ABOVE_100" -> one(
                    cci(period), PythonRule.CROSS_ABOVE, Operand.constant(-100));
            case "CCI_CROSSES_ABOVE_ZERO" -> one(
                    cci(period), PythonRule.CROSS_ABOVE, Operand.constant(0));
            case "ADX_TREND_STRENGTH" -> one(
                    simple("adx", period, reasons), PythonRule.GT,
                    Operand.constant(doubleParam(p, "threshold", 25)));
            case "ROC_TURNS_POSITIVE" -> one(
                    talibWithPeriod("ROC", period), PythonRule.CROSS_ABOVE, Operand.constant(0));
            case "MOMENTUM_ABOVE_THRESHOLD" -> one(
                    talibWithPeriod("MOM", period), PythonRule.GT,
                    Operand.constant(doubleParam(p, "threshold", 0)));
            case "OBV_RISING" -> one(
                    Operand.talib("OBV", null), PythonRule.GT,
                    Operand.talib("OBV", null).withOffset(intParam(p, "lookbackPeriod", 5)));
            case "BOLLINGER_LOWER_REBOUND" -> one(
                    Operand.price("close"), PythonRule.CROSS_ABOVE, bbands("bbands.lower", p, reasons));
            case "BB_MEAN_REVERSION" -> one(
                    Operand.price("close"), PythonRule.CROSS_ABOVE, bbands("bbands.middle", p, reasons));
            case "BOLLINGER_SQUEEZE_BREAKOUT", "ATR_EXPANSION_BREAKOUT" -> atrRatio(p, reasons);
            case "VOLUME_SPIKE_BREAKOUT", "VOLUME_SPIKE" -> one(
                    Operand.price("volume"), PythonRule.GTE,
                    avgVolume(intParam(p, "lookbackPeriod", 20), doubleParam(p, "minRatio", 1.5), reasons));
            case "INSIDE_BAR_BREAKOUT" -> List.of(
                    Condition.of(Operand.price("high").withOffset(1), PythonRule.LT,
                            Operand.price("high").withOffset(2)),
                    Condition.of(Operand.price("low").withOffset(1), PythonRule.GT,
                            Operand.price("low").withOffset(2)),
                    Condition.of(Operand.price("close"), PythonRule.GT,
                            Operand.price("high").withOffset(2)));
            case "HIGHER_HIGH_BREAKOUT" -> {
                int n = intParam(p, "lookbackPeriod", 10);
                Operand highest = highest(n, reasons);
                yield List.of(
                        Condition.of(highest, PythonRule.GT, highest.withOffset(n)),
                        Condition.of(Operand.price("close"), PythonRule.GT, highest));
            }
            default -> chartPattern(key, p, true);
        };
    }

    // ================================================================ 청산 규칙

    private static List<Condition> toExit(RuleDefinition r, List<String> reasons) {
        String ind = r.indicator().trim();
        Map<String, Object> p = r.params();
        double val = r.valueOrDefault(0);
        String key = ind.toUpperCase(Locale.ROOT);

        List<Condition> shared = toShared(ind, key, r, reasons, false);
        if (shared != null) return shared;

        String ma = maName(p);
        int shortP = intParam(p, "shortPeriod", 5);
        int longP = intParam(p, "longPeriod", 20);
        int period = intParam(p, "period", 14);
        int lookback = intParam(p, "lookbackPeriod", 20);

        return switch (key) {
            // RsiOverboughtExitRule 은 >= 로 판정한다 (> 아님).
            case "RSI", "RSI_OVERBOUGHT", "RSI_OVERBOUGHT_EXIT" -> one(
                    rsi(period, reasons), PythonRule.GTE,
                    Operand.constant(val > 0 ? val : doubleParam(p, "overbought", 70)));
            case "RSI_DROPS_BELOW" -> one(
                    rsi(period, reasons), PythonRule.CROSS_BELOW,
                    Operand.constant(doubleParam(p, "threshold", 50)));
            case "SMA_CROSSOVER", "MA_CROSSOVER", "MA_CROSS_DOWN" -> one(
                    movingAverage(ma, shortP, reasons), PythonRule.CROSS_BELOW,
                    movingAverage(ma, longP, reasons));
            case "EMA_CROSS_DOWN" -> one(
                    movingAverage("ema", shortP, reasons), PythonRule.CROSS_BELOW,
                    movingAverage("ema", longP, reasons));
            case "BREAKOUT", "DONCHIAN_BREAKDOWN", "BREAKOUT_FAILURE" -> one(
                    Operand.price("close"), PythonRule.LT, lowest(lookback, reasons));
            // STOCH_K_MINUS_D cross_below 0  ≡  stoch.k cross_below stoch.d
            case "STOCH_OVERBOUGHT_CROSS" -> one(
                    stoch("stoch.k", p, reasons), PythonRule.CROSS_BELOW, stoch("stoch.d", p, reasons));
            case "MACD_BEARISH_CROSS" -> one(
                    macd("macd.line", p, reasons), PythonRule.CROSS_BELOW, macd("macd.signal", p, reasons));
            case "MACD_BELOW_ZERO" -> one(
                    macd("macd.line", p, reasons), PythonRule.LT, Operand.constant(0));
            case "PRICE_CLOSES_BELOW_SMA", "PRICE_BELOW_SMA_EXIT" -> one(
                    Operand.price("close"), PythonRule.LT, movingAverage("sma", period, reasons));
            case "PRICE_CLOSES_BELOW_EMA" -> one(
                    Operand.price("close"), PythonRule.LT, movingAverage("ema", period, reasons));
            case "BOLLINGER_UPPER_TOUCH" -> one(
                    Operand.price("close"), PythonRule.GTE, bbands("bbands.upper", p, reasons));
            case "BOLLINGER_MEAN_REVERSION_EXIT" -> one(
                    Operand.price("close"), PythonRule.CROSS_BELOW, bbands("bbands.middle", p, reasons));
            case "CCI_DROPS_BELOW_100" -> one(cci(period), PythonRule.LT, Operand.constant(100));
            case "CCI_DROPS_BELOW_ZERO" -> one(cci(period), PythonRule.LT, Operand.constant(0));
            case "ADX_WEAK_TREND" -> one(
                    simple("adx", period, reasons), PythonRule.LT,
                    Operand.constant(doubleParam(p, "threshold", 20)));
            default -> chartPattern(key, p, false);
        };
    }

    // ================================================================ 필터

    private static List<Condition> toFilter(RuleDefinition r, List<String> reasons) {
        String ind = r.indicator().trim();
        Map<String, Object> p = r.params();
        String key = ind.toUpperCase(Locale.ROOT);

        if (TaSeries.isTaLib(ind)) return talibRule(ind, r, reasons);

        return switch (key) {
            case "PRICE_ABOVE_SMA", "ABOVE_MA" -> one(
                    Operand.price("close"), PythonRule.GT,
                    movingAverage(maName(p), intParam(p, "period", 200), reasons));
            case "VOLUME" -> one(
                    Operand.price("volume"), PythonRule.GTE,
                    avgVolume(intParam(p, "lookbackPeriod", 20), doubleParam(p, "minRatio", 1.0), reasons));
            default -> null;
        };
    }

    // ================================================================ 진입·청산 공통

    /** 진입/청산 어느 쪽에서나 같게 처리되는 것들. 해당 없으면 null. */
    private static List<Condition> toShared(String ind, String key, RuleDefinition r,
                                            List<String> reasons, boolean entrySide) {
        if (TaSeries.isTaLib(ind)) return talibRule(ind, r, reasons);
        if ("PER".equals(key) || "EPS".equals(key)) {
            String op = pythonOp(r.condition(), entrySide ? PythonRule.GT : PythonRule.GT, ind, reasons);
            return one(Operand.fundamental(key.toLowerCase(Locale.ROOT)), op,
                    Operand.constant(r.valueOrDefault(0)));
        }
        return null;
    }

    /** {@code TALIB:NAME} / {@code TALIB:NAME.output} → talib 또는 candle 피연산자. */
    private static List<Condition> talibRule(String indicator, RuleDefinition r, List<String> reasons) {
        String func = TaSeries.functionOf(indicator);
        String output = TaSeries.outputOf(indicator);
        TaRegistry.Spec spec = TaRegistry.find(func);
        if (spec == null) {
            reasons.add("파이썬에 없는 TA-Lib 함수다: " + func);
            return List.of();
        }
        Map<String, Object> args = new LinkedHashMap<>();
        for (TaRegistry.Param param : spec.params()) {
            double v = doubleParam(r.params(), param.name(), param.defaultValue());
            args.put(param.name(), param.isInt() ? (Object) (int) v : (Object) v);
        }
        Operand operand = spec.isPattern()
                ? Operand.candle(func, args)
                : Operand.talib(output == null || output.isBlank() ? func : func + "." + output, args);

        String op = pythonOp(r.condition(), PythonRule.GT, indicator, reasons);
        return one(operand, op, Operand.constant(r.valueOrDefault(0)));
    }

    /** 차트 패턴 20종. 강세는 {@code > 0}, 약세는 {@code < 0}. 해당 없으면 null(= 못 옮김). */
    private static List<Condition> chartPattern(String key, Map<String, Object> params, boolean entrySide) {
        boolean bullish = BULLISH_PATTERNS.contains(key);
        boolean bearish = BEARISH_PATTERNS.contains(key);
        if (!bullish && !bearish) return null;

        Map<String, Object> args = new LinkedHashMap<>();
        params.forEach((k, v) -> {
            if (v instanceof Number n) args.put(k, PythonRule.number(n.doubleValue()));
        });
        Operand operand = Operand.pattern(key.toLowerCase(Locale.ROOT), args);
        return one(operand, bullish ? PythonRule.GT : PythonRule.LT, Operand.constant(0));
    }

    // ================================================================ 보호 청산

    private static ProtectiveExit toProtectiveExit(RuleDefinition r) {
        Map<String, Object> p = r.params();
        double val = r.valueOrDefault(0);
        return switch (r.indicator().trim().toUpperCase(Locale.ROOT)) {
            case "STOP_LOSS" -> new ProtectiveExit("STOP_LOSS", "stop_pct",
                    PythonRule.number(val > 0 ? val : doubleParam(p, "value", 5)), "퍼센트");
            case "TAKE_PROFIT" -> new ProtectiveExit("TAKE_PROFIT", "take_profit_pct",
                    PythonRule.number(val > 0 ? val : doubleParam(p, "value", 15)), "퍼센트");
            case "TRAILING_STOP" -> new ProtectiveExit("TRAILING_STOP", "trailing_pct",
                    PythonRule.number(val > 0 ? val : doubleParam(p, "value", 5)), "퍼센트");
            case "MAX_BARS_HOLDING" -> new ProtectiveExit("MAX_BARS_HOLDING", "max_bars_held",
                    intParam(p, "maxBars", 20), "봉 수");
            case "ATR_STOP", "ATR_STOP_LOSS" -> new ProtectiveExit("ATR_STOP", "atr_stop_mult",
                    PythonRule.number(doubleParam(p, "atrMultiplier", 2.0)), "ATR 의 배수 (퍼센트 아님)");
            case "ATR_TRAILING_STOP" -> new ProtectiveExit("ATR_TRAILING_STOP", "atr_trailing_mult",
                    PythonRule.number(doubleParam(p, "atrMultiplier", 2.0)), "ATR 의 배수 (퍼센트 아님)");
            case "CHANDELIER_EXIT" -> new ProtectiveExit("CHANDELIER_EXIT", "chandelier_mult",
                    PythonRule.number(doubleParam(p, "atrMultiplier", 2.5)), "ATR 의 배수 (퍼센트 아님)");
            default -> null;
        };
    }

    /** ATR 계열은 배수와 기간을 둘 다 옮겨야 한다. */
    private static ProtectiveExit secondProtectiveExit(RuleDefinition r) {
        String key = r.indicator().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("ATR_STOP", "ATR_STOP_LOSS", "ATR_TRAILING_STOP", "CHANDELIER_EXIT").contains(key)) {
            return null;
        }
        return new ProtectiveExit(key, "atr_period", intParam(r.params(), "atrPeriod", 14), "봉 수");
    }

    private static void addIfPositive(List<ProtectiveExit> out, String javaField, String pythonKey, double value) {
        if (value > 0) out.add(new ProtectiveExit(javaField, pythonKey, PythonRule.number(value), "퍼센트"));
    }

    // ================================================================ 피연산자 만들기

    private static List<Condition> one(Operand left, String op, Operand right) {
        return new ArrayList<>(List.of(Condition.of(left, op, right)));
    }

    private static Operand rsi(int period, List<String> reasons) {
        return simple("rsi", period, reasons);
    }

    private static Operand movingAverage(String name, int period, List<String> reasons) {
        return simple(name, period, reasons);
    }

    /** period 하나만 받는 지표(sma/ema/rsi/atr/adx). 파이썬은 1 미만을 거부한다. */
    private static Operand simple(String name, int period, List<String> reasons) {
        if (period < 1) {
            reasons.add(name + " 기간이 " + period + " 다 — 파이썬은 1 이상만 받는다.");
        }
        return Operand.indicator(name, PythonRule.args("period", period));
    }

    private static Operand cci(int period) {
        return talibWithPeriod("CCI", period);
    }

    private static Operand talibWithPeriod(String func, int period) {
        return Operand.talib(func, PythonRule.args("timeperiod", period));
    }

    private static Operand macd(String name, Map<String, Object> p, List<String> reasons) {
        int fast = intParam(p, "fastPeriod", 12);
        int slow = intParam(p, "slowPeriod", 26);
        if (fast >= slow) {
            reasons.add("MACD 의 fast(" + fast + ")가 slow(" + slow + ") 이상이다 — 파이썬이 거부한다.");
        }
        return Operand.indicator(name, PythonRule.args(
                "fast", fast, "slow", slow, "signal", intParam(p, "signalPeriod", 9)));
    }

    /**
     * 자바 스토캐스틱은 kPeriod·dPeriod 둘뿐이고 %K 를 평활하지 않는다.
     * 파이썬은 fastk·slowk·slowd 셋을 받으므로 dPeriod 를 slowk·slowd 에 함께 쓴다.
     */
    private static Operand stoch(String name, Map<String, Object> p, List<String> reasons) {
        int k = intParam(p, "kPeriod", 14);
        int d = intParam(p, "dPeriod", 3);
        if (k < 1 || d < 1) reasons.add("스토캐스틱 기간은 1 이상이어야 한다.");
        return Operand.indicator(name, PythonRule.args("fastk", k, "slowk", d, "slowd", d));
    }

    private static Operand bbands(String name, Map<String, Object> p, List<String> reasons) {
        int period = intParam(p, "period", 14);
        double nbdev = doubleParam(p, "stdDev", 2.0);
        if (period < 1) reasons.add("볼린저 기간은 1 이상이어야 한다.");
        if (nbdev <= 0) reasons.add("볼린저 표준편차 배수는 0보다 커야 한다.");
        return Operand.indicator(name, PythonRule.args("period", period, "nbdev", PythonRule.number(nbdev)));
    }

    /** 현재 봉을 제외한 직전 N봉의 최고가. 파이썬은 2 이상만 받는다. */
    private static Operand highest(int period, List<String> reasons) {
        return windowOperand("highest", period, 2, reasons);
    }

    private static Operand lowest(int period, List<String> reasons) {
        return windowOperand("lowest", period, 2, reasons);
    }

    private static Operand avgVolume(int period, double minRatio, List<String> reasons) {
        return windowOperand("avg_volume", period, 1, reasons).withMult(minRatio);
    }

    private static Operand windowOperand(String name, int period, int least, List<String> reasons) {
        if (period < least) {
            reasons.add(name + " 기간이 " + period + " 다 — 파이썬은 " + least + " 이상만 받는다.");
        }
        return Operand.window(name, period);
    }

    /**
     * RSI 과매도 진입. {@code requireRebound}(기본 참)면 <b>단순히 30 아래</b>가 아니라
     * "과매도였다가 되올라온" 것이다 — 자바 {@code RsiOversoldEntryRule} 이 그렇게 판정한다.
     *
     * <pre>
     * 되돌림 필요:  prevRsi &lt;= oversold  AND  rsi &gt; oversold  AND  rsi &lt; overbought
     *               = rsi cross_above oversold  AND  rsi &lt; overbought
     * 되돌림 불필요: rsi &lt;= oversold
     * </pre>
     */
    private static List<Condition> rsiOversold(Map<String, Object> p, double val, int period,
                                               List<String> reasons) {
        double oversold = val > 0 ? val : doubleParam(p, "oversold", 30);
        Operand rsi = rsi(period, reasons);
        if (!boolParam(p, "requireRebound", true)) {
            return one(rsi, PythonRule.LTE, Operand.constant(oversold));
        }
        List<Condition> out = one(rsi, PythonRule.CROSS_ABOVE, Operand.constant(oversold));
        out.add(Condition.of(rsi, PythonRule.LT,
                Operand.constant(doubleParam(p, "overbought", 70))));
        return out;
    }

    /**
     * 돌파. 자바 {@code BreakoutEntryRule} 이 실제로 보는 것을 그대로 편다.
     *
     * <p>{@code useCloseOnly}(기본 참)일 때 자바는 <b>저항선이 낮아지지 않았을 것</b>도 함께 본다
     * ({@code resistance >= prevResistance}). prevResistance 는 한 봉 더 긴 구간의 최고가라
     * 언제나 resistance 이상이므로, 이 조건은 "가장 오래된 봉이 신고가가 아니었다"는 뜻이고
     * {@code highest(N) >= highest(N+1)} 로 적힌다. 빠뜨리면 파이썬이 자바보다 자주 산다.
     *
     * <p>확인폭은 자바가 {@code resistance * (1 + pct)} 로 계산한다 — <b>100 으로 나누지 않는다.</b>
     * 화면 라벨은 "확인%" 지만 실제 계산이 이러므로 자바가 돌린 그대로 내보낸다.
     */
    private static List<Condition> breakout(int period, double confirmPct, boolean useCloseOnly,
                                            List<String> reasons) {
        Operand resistance = highest(period, reasons);
        List<Condition> out;
        if (confirmPct > 0) {
            // close >= resistance*(1+pct) 는 close > resistance 를 함의하므로 한 줄로 족하다.
            out = one(Operand.price("close"), PythonRule.GTE, resistance.withMult(1 + confirmPct));
        } else {
            out = one(useCloseOnly ? Operand.price("close") : Operand.price("high"),
                    PythonRule.GT, resistance);
        }
        if (useCloseOnly) {
            out.add(Condition.of(resistance, PythonRule.GTE, highest(period + 1, reasons)));
        }
        return out;
    }

    private static List<Condition> atrRatio(Map<String, Object> p, List<String> reasons) {
        // IndicatorValueHelper 의 ATR_RATIO 는 atrPeriod 가 아니라 period 를 읽는다.
        int period = intParam(p, "period", 14);
        int lb = intParam(p, "lookbackPeriod", 10);
        double ratio = doubleParam(p, "expansionRatio", 1.2);
        Operand atr = simple("atr", period, reasons);
        return one(atr, PythonRule.GT, atr.withOffset(lb).withMult(ratio));
    }

    // ================================================================ 잡다한 것

    private static String pythonOp(String condition, String fallback, String indicator, List<String> reasons) {
        if (condition == null || condition.isBlank()) return fallback;
        return switch (condition.trim().toUpperCase(Locale.ROOT).replace(" ", "")) {
            case ">", "GT" -> PythonRule.GT;
            case "<", "LT" -> PythonRule.LT;
            case ">=", "GTE" -> PythonRule.GTE;
            case "<=", "LTE" -> PythonRule.LTE;
            case "CROSSESABOVE", "CROSSES_ABOVE", "CROSSABOVE" -> PythonRule.CROSS_ABOVE;
            case "CROSSESBELOW", "CROSSES_BELOW", "CROSSBELOW" -> PythonRule.CROSS_BELOW;
            default -> {
                reasons.add(indicator + " 의 조건 '" + condition + "' 은 파이썬에 없는 연산자다 "
                        + "(가능: > < >= <= 상향돌파 하향돌파).");
                yield fallback;
            }
        };
    }

    private static String maName(Map<String, Object> p) {
        Object v = p == null ? null : p.get("maType");
        return v != null && "EMA".equalsIgnoreCase(v.toString().trim()) ? "ema" : "sma";
    }

    private static int intParam(Map<String, Object> p, String key, int def) {
        if (p == null) return def;
        Object v = p.get(key);
        if (v == null) return def;
        if (v instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(v.toString().trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean boolParam(Map<String, Object> p, String key, boolean def) {
        if (p == null) return def;
        Object v = p.get(key);
        if (v == null) return def;
        if (v instanceof Boolean b) return b;
        return Boolean.parseBoolean(v.toString().trim());
    }

    private static double doubleParam(Map<String, Object> p, String key, double def) {
        if (p == null) return def;
        Object v = p.get(key);
        if (v == null) return def;
        if (v instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(v.toString().trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
