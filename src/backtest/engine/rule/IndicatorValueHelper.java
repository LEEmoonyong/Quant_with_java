package backtest.engine.rule;

import backtest.engine.Bar;
import backtest.engine.Indicators;
import backtest.engine.StrategyContext;

import java.util.List;
import java.util.Map;

/**
 * StrategyContext에서 지표 값을 조회하는 헬퍼.
 * IndicatorService가 있으면 캐시를 사용하고, 없으면 Indicators 직접 호출.
 */
public final class IndicatorValueHelper {

    private IndicatorValueHelper() {}

    /** 단일 값 지표의 현재 값. NaN이면 평가 불가 */
    public static double getValue(StrategyContext ctx, String indicatorType, Map<String, Object> params, int index) {
        List<Bar> bars = ctx.bars();
        if (index < 0 || index >= bars.size()) return Double.NaN;

        // "TALIB:" 로 시작하면 TA-Lib 호환 계산을 쓴다. 접두어 없는 이름은 예전 계산식 그대로다
        // (이미 그 값으로 돌린 백테스트가 있어 바꾸면 안 된다).
        if (backtest.engine.talib.TaSeries.isTaLib(indicatorType)) {
            return backtest.engine.talib.TaSeries.valueAt(bars, indicatorType, params, index);
        }

        var svc = ctx.indicatorService();
        int p = intParam(params, "period", 14);
        int kp = intParam(params, "kPeriod", 14);
        int dp = intParam(params, "dPeriod", 3);
        int fp = intParam(params, "fastPeriod", 12);
        int sp = intParam(params, "slowPeriod", 26);
        int sig = intParam(params, "signalPeriod", 9);
        double std = doubleParam(params, "stdDev", 2.0);

        return switch (indicatorType.toUpperCase()) {
            case "RSI" -> svc != null ? svc.rsiAt(bars, p, index) : Indicators.rsi(bars, 0, index + 1, p);
            case "SMA" -> svc != null ? svc.smaAt(bars, p, index) : Indicators.sma(bars, Math.max(0, index - p + 1), index + 1);
            case "EMA" -> svc != null ? svc.emaAt(bars, p, index) : Indicators.ema(bars, 0, index + 1, p);
            case "ATR" -> svc != null ? svc.atrAt(bars, p, index) : Indicators.atr(bars, index - p, index + 1, p);
            case "ADX" -> svc != null ? svc.adxAt(bars, p, index) : at(ctx, "adx", p, index);
            case "ROC" -> svc != null ? svc.rocAt(bars, p, index) : at(ctx, "roc", p, index);
            case "CCI" -> svc != null ? svc.cciAt(bars, p, index) : at(ctx, "cci", p, index);
            case "OBV" -> svc != null ? svc.obvAt(bars, index) : at(ctx, "obv", -1, index);
            case "STOCH_K" -> svc != null ? svc.stochKAt(bars, kp, dp, index) : stochK(ctx, kp, dp, index);
            case "STOCH_D" -> svc != null ? svc.stochDAt(bars, kp, dp, index) : stochD(ctx, kp, dp, index);
            case "MACD_HISTOGRAM" -> {
                var macd = svc != null ? svc.macd(bars, fp, sp, sig) : Indicators.macdSeries(bars, fp, sp, sig);
                yield index < macd.histogram().length ? macd.histogram()[index] : Double.NaN;
            }
            case "MACD_LINE" -> {
                var macd = svc != null ? svc.macd(bars, fp, sp, sig) : Indicators.macdSeries(bars, fp, sp, sig);
                yield index < macd.macdLine().length ? macd.macdLine()[index] : Double.NaN;
            }
            case "BB_UPPER" -> {
                var bb = svc != null ? svc.bollingerBands(bars, p, std) : Indicators.bollingerSeries(bars, p, std);
                yield index < bb.upper().length ? bb.upper()[index] : Double.NaN;
            }
            case "CLOSE_MINUS_BB_UPPER" -> {
                double c = bars.get(index).close();
                var bb = svc != null ? svc.bollingerBands(bars, p, std) : Indicators.bollingerSeries(bars, p, std);
                double upper = index < bb.upper().length ? bb.upper()[index] : Double.NaN;
                yield Double.isNaN(upper) ? Double.NaN : c - upper;
            }
            case "BB_LOWER" -> {
                var bb = svc != null ? svc.bollingerBands(bars, p, std) : Indicators.bollingerSeries(bars, p, std);
                yield index < bb.lower().length ? bb.lower()[index] : Double.NaN;
            }
            case "CLOSE_MINUS_BB_LOWER" -> {
                double c = bars.get(index).close();
                var bb = svc != null ? svc.bollingerBands(bars, p, std) : Indicators.bollingerSeries(bars, p, std);
                double lower = index < bb.lower().length ? bb.lower()[index] : Double.NaN;
                yield Double.isNaN(lower) ? Double.NaN : c - lower;
            }
            case "CLOSE_MINUS_BB_MIDDLE" -> {
                double c = bars.get(index).close();
                var bb = svc != null ? svc.bollingerBands(bars, p, std) : Indicators.bollingerSeries(bars, p, std);
                double mid = index < bb.middle().length ? bb.middle()[index] : Double.NaN;
                yield Double.isNaN(mid) ? Double.NaN : c - mid;
            }
            case "BB_MIDDLE" -> {
                var bb = svc != null ? svc.bollingerBands(bars, p, std) : Indicators.bollingerSeries(bars, p, std);
                yield index < bb.middle().length ? bb.middle()[index] : Double.NaN;
            }
            case "CLOSE" -> bars.get(index).close();
            case "HIGH", "HH" -> Indicators.highest(bars, Math.max(0, index - p + 1), index + 1);
            case "LOW", "LL" -> Indicators.lowest(bars, Math.max(0, index - p + 1), index + 1);
            case "CLOSE_MINUS_SMA" -> {
                double c = bars.get(index).close();
                double sma = svc != null ? svc.smaAt(bars, p, index) : Indicators.sma(bars, Math.max(0, index - p + 1), index + 1);
                yield c - sma;
            }
            case "CLOSE_MINUS_EMA" -> {
                double c = bars.get(index).close();
                double ema = svc != null ? svc.emaAt(bars, p, index) : Indicators.ema(bars, 0, index + 1, p);
                yield c - ema;
            }
            case "STOCH_K_MINUS_D" -> {
                double k = svc != null ? svc.stochKAt(bars, kp, dp, index) : stochK(ctx, kp, dp, index);
                double d = svc != null ? svc.stochDAt(bars, kp, dp, index) : stochD(ctx, kp, dp, index);
                yield k - d;
            }
            case "EMA_FAST_MINUS_SLOW" -> {
                int emaShort = intParam(params, "shortPeriod", 50);
                int emaLong = intParam(params, "longPeriod", 200);
                double fast = svc != null ? svc.emaAt(bars, emaShort, index) : Indicators.ema(bars, 0, index + 1, emaShort);
                double slow = svc != null ? svc.emaAt(bars, emaLong, index) : Indicators.ema(bars, 0, index + 1, emaLong);
                yield fast - slow;
            }
            case "MOMENTUM" -> {
                if (index < p) yield Double.NaN;
                yield bars.get(index).close() - bars.get(index - p).close();
            }
            case "ATR_RATIO" -> {
                int lb = intParam(params, "lookbackPeriod", 10);
                if (index < lb || index < p) yield Double.NaN;
                double atrNow = svc != null ? svc.atrAt(bars, p, index) : Indicators.atr(bars, Math.max(0, index - p), index + 1, p);
                double atrPrev = svc != null ? svc.atrAt(bars, p, index - lb) : Indicators.atr(bars, Math.max(0, index - lb - p), index - lb + 1, p);
                yield atrPrev == 0 ? 1 : atrNow / atrPrev;
            }
            case "OBV_DELTA" -> {
                int lb = intParam(params, "lookbackPeriod", 5);
                if (index < lb) yield Double.NaN;
                double obvCur = svc != null ? svc.obvAt(bars, index) : at(ctx, "obv", -1, index);
                double obvPrev = svc != null ? svc.obvAt(bars, index - lb) : at(ctx, "obv", -1, index - lb);
                yield obvCur - obvPrev;
            }
            default -> Double.NaN;
        };
    }

    /** Crossover용: fast, slow 두 시리즈의 현재/이전 값. [fastCurr, slowCurr, fastPrev, slowPrev] */
    public static double[] getCrossoverValues(StrategyContext ctx, String maType, int shortPeriod, int longPeriod, int index) {
        List<Bar> bars = ctx.bars();
        if (index < 1 || index >= bars.size()) return null;

        var svc = ctx.indicatorService();
        double fastCurr = "EMA".equalsIgnoreCase(maType)
                ? (svc != null ? svc.emaAt(bars, shortPeriod, index) : Indicators.ema(bars, 0, index + 1, shortPeriod))
                : (svc != null ? svc.smaAt(bars, shortPeriod, index) : Indicators.sma(bars, index - shortPeriod + 1, index + 1));
        double slowCurr = "EMA".equalsIgnoreCase(maType)
                ? (svc != null ? svc.emaAt(bars, longPeriod, index) : Indicators.ema(bars, 0, index + 1, longPeriod))
                : (svc != null ? svc.smaAt(bars, longPeriod, index) : Indicators.sma(bars, index - longPeriod + 1, index + 1));
        double fastPrev = "EMA".equalsIgnoreCase(maType)
                ? (svc != null ? svc.emaAt(bars, shortPeriod, index - 1) : Indicators.ema(bars, 0, index, shortPeriod))
                : (svc != null ? svc.smaAt(bars, shortPeriod, index - 1) : Indicators.sma(bars, index - shortPeriod, index));
        double slowPrev = "EMA".equalsIgnoreCase(maType)
                ? (svc != null ? svc.emaAt(bars, longPeriod, index - 1) : Indicators.ema(bars, 0, index, longPeriod))
                : (svc != null ? svc.smaAt(bars, longPeriod, index - 1) : Indicators.sma(bars, index - longPeriod, index));

        return new double[] { fastCurr, slowCurr, fastPrev, slowPrev };
    }

    private static double at(StrategyContext ctx, String type, int period, int index) {
        List<Bar> bars = ctx.bars();
        if (index < 0 || index >= bars.size()) return Double.NaN;
        return switch (type) {
            case "roc" -> {
                double[] arr = Indicators.rocSeries(bars, period);
                yield index < arr.length ? arr[index] : 0;
            }
            case "cci" -> {
                double[] arr = Indicators.cciSeries(bars, period);
                yield index < arr.length ? arr[index] : 0;
            }
            case "obv" -> {
                double[] arr = Indicators.obvSeries(bars);
                yield index < arr.length ? arr[index] : 0;
            }
            case "adx" -> {
                double[] arr = Indicators.adxSeries(bars, period);
                yield index < arr.length ? arr[index] : 0;
            }
            default -> Double.NaN;
        };
    }

    private static double stochK(StrategyContext ctx, int kPeriod, int dPeriod, int index) {
        var r = Indicators.stochSeries(ctx.bars(), kPeriod, dPeriod);
        return index < r.k().length ? r.k()[index] : 50;
    }

    private static double stochD(StrategyContext ctx, int kPeriod, int dPeriod, int index) {
        var r = Indicators.stochSeries(ctx.bars(), kPeriod, dPeriod);
        return index < r.d().length ? r.d()[index] : 50;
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
}
