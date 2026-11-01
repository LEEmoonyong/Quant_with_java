package backtest.engine.risk;

import backtest.engine.Bar;

import java.util.List;

/**
 * 시장 레짐 판별. 변동성·추세 기반.
 */
@FunctionalInterface
public interface RegimeFilter {

    MarketRegime getRegime(List<Bar> bars, int currentIndex);

    /**
     * 단순 이동평균·변동성 기반. MOMENTUM_CANDLES 구간의 수익률과 변동성 사용.
     */
    static RegimeFilter simple(int lookback, double volThreshold) {
        return (bars, idx) -> {
            if (bars == null || idx < lookback) return MarketRegime.UNKNOWN;
            double sumRet = 0;
            double sumSq = 0;
            for (int i = idx - lookback + 1; i <= idx && i > 0; i++) {
                double prev = bars.get(i - 1).close();
                if (prev <= 0) continue;
                double r = (bars.get(i).close() - prev) / prev;
                sumRet += r;
                sumSq += r * r;
            }
            int n = lookback;
            double meanRet = sumRet / n;
            double vol = Math.sqrt(sumSq / n - meanRet * meanRet);
            if (vol >= volThreshold) return MarketRegime.HIGH_VOLATILITY;
            if (meanRet > 0.001) return MarketRegime.BULL;
            if (meanRet < -0.001) return MarketRegime.BEAR;
            return MarketRegime.SIDEWAYS;
        };
    }
}
