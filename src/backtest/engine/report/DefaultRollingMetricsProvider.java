package backtest.engine.report;

import java.util.ArrayList;
import java.util.List;

/**
 * Rolling Sharpe, Rolling Drawdown 기본 구현.
 * 0으로 나누기, 표본 부족 등 edge case 방어.
 */
public final class DefaultRollingMetricsProvider implements RollingMetricsProvider {

    private static final int TRADING_DAYS_PER_YEAR = 252;

    @Override
    public List<Double> rollingSharpe(List<Double> equityCurve, int window) {
        List<Double> result = new ArrayList<>();
        if (equityCurve == null || equityCurve.size() < window + 2 || window < 2) {
            return result;
        }
        List<Double> returns = periodReturns(equityCurve);
        if (returns.size() < window) return result;

        for (int i = window - 1; i < returns.size(); i++) {
            double mean = 0;
            for (int j = i - window + 1; j <= i; j++) mean += returns.get(j);
            mean /= window;

            double variance = 0;
            for (int j = i - window + 1; j <= i; j++) {
                double d = returns.get(j) - mean;
                variance += d * d;
            }
            variance /= window;
            double std = variance > 0 ? Math.sqrt(variance) : 0;
            double sharpe = std > 0 ? (mean / std) * Math.sqrt(TRADING_DAYS_PER_YEAR) : 0;
            result.add(sharpe);
        }
        return result;
    }

    @Override
    public List<Double> rollingDrawdown(List<Double> equityCurve, int window) {
        List<Double> result = new ArrayList<>();
        if (equityCurve == null || equityCurve.size() < 2 || window < 1) {
            return result;
        }
        for (int end = window; end < equityCurve.size(); end++) {
            int wStart = end - window;
            double peak = equityCurve.get(wStart);
            double maxDd = 0;
            for (int i = wStart; i <= end; i++) {
                double e = equityCurve.get(i);
                if (e > peak) peak = e;
                double dd = peak > 0 ? ((peak - e) / peak) * 100.0 : 0;
                if (dd > maxDd) maxDd = dd;
            }
            result.add(maxDd);
        }
        return result;
    }

    private static List<Double> periodReturns(List<Double> equityCurve) {
        List<Double> ret = new ArrayList<>();
        for (int i = 1; i < equityCurve.size(); i++) {
            double prev = equityCurve.get(i - 1);
            if (prev > 0) ret.add((equityCurve.get(i) - prev) / prev);
        }
        return ret;
    }
}
