package backtest.engine.regime;

import backtest.engine.Bar;
import backtest.engine.Indicators;
import backtest.engine.risk.MarketRegime;

import java.util.List;

/**
 * MA slope, volatility, benchmark trend, breadth 기반 복합 레짐 감지기.
 * <ul>
 *   <li>MA slope: 추세 방향 (양수=상승, 음수=하락)</li>
 *   <li>Volatility: 변동성 임계 초과 시 HIGH_VOLATILITY</li>
 *   <li>Benchmark trend: 벤치마크 수익률 방향 확인</li>
 *   <li>Breadth: advance/decline 비율로 시장 폭 확인</li>
 * </ul>
 */
public class CompositeRegimeDetector implements RegimeDetector {

    private final int maPeriod;
    private final int maSlopeLookback;
    private final int volatilityPeriod;
    private final double volatilityThreshold;   // ATR/price 또는 return std 임계
    private final int benchmarkMaPeriod;
    private final double maSlopeBullThreshold;
    private final double maSlopeBearThreshold;
    private final double breadthBullThreshold;  // A/D ratio
    private final double breadthBearThreshold;
    private final boolean useBenchmark;
    private final boolean useBreadth;

    private CompositeRegimeDetector(Builder b) {
        this.maPeriod = b.maPeriod;
        this.maSlopeLookback = b.maSlopeLookback;
        this.volatilityPeriod = b.volatilityPeriod;
        this.volatilityThreshold = b.volatilityThreshold;
        this.benchmarkMaPeriod = b.benchmarkMaPeriod;
        this.maSlopeBullThreshold = b.maSlopeBullThreshold;
        this.maSlopeBearThreshold = b.maSlopeBearThreshold;
        this.breadthBullThreshold = b.breadthBullThreshold;
        this.breadthBearThreshold = b.breadthBearThreshold;
        this.useBenchmark = b.useBenchmark;
        this.useBreadth = b.useBreadth;
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public MarketRegime detect(List<Bar> bars, int currentIndex, RegimeDetectorInput input) {
        if (bars == null || currentIndex < 0 || currentIndex >= bars.size()) {
            return MarketRegime.UNKNOWN;
        }
        int minLen = Math.max(maPeriod + maSlopeLookback, volatilityPeriod + 1);
        if (currentIndex < minLen) return MarketRegime.UNKNOWN;

        double price = bars.get(currentIndex).close();
        if (price <= 0) return MarketRegime.UNKNOWN;

        // 1. 변동성 체크 (최우선)
        double vol = computeVolatility(bars, currentIndex, input);
        if (vol >= volatilityThreshold) return MarketRegime.HIGH_VOLATILITY;

        // 2. MA slope
        double maSlope = computeMaSlope(bars, currentIndex, input);
        MarketRegime slopeRegime = slopeToRegime(maSlope);

        // 3. Benchmark 확인
        if (useBenchmark && input != null && input.hasBenchmark()) {
            MarketRegime benchRegime = benchmarkRegime(input.benchmarkBars(), currentIndex);
            if (benchRegime != MarketRegime.UNKNOWN) {
                slopeRegime = majorityRegime(slopeRegime, benchRegime);
            }
        }

        // 4. Breadth 확인
        if (useBreadth && input != null && input.hasBreadth()) {
            double ad = input.advanceDeclineRatio();
            if (ad >= breadthBullThreshold) slopeRegime = slopeRegime == MarketRegime.BEAR ? MarketRegime.SIDEWAYS : slopeRegime;
            else if (ad <= breadthBearThreshold) slopeRegime = slopeRegime == MarketRegime.BULL ? MarketRegime.SIDEWAYS : slopeRegime;
        }

        return slopeRegime;
    }

    private double computeVolatility(List<Bar> bars, int idx, RegimeDetectorInput input) {
        double atr = atr(bars, idx, input);
        double price = bars.get(idx).close();
        if (price <= 0) return 0;
        return atr / price;
    }

    private double atr(List<Bar> bars, int idx, RegimeDetectorInput input) {
        if (input != null && input.indicatorSource() != null) {
            return input.indicatorSource().atrAt(bars, volatilityPeriod, idx);
        }
        return Indicators.atr(bars, Math.max(0, idx - volatilityPeriod), idx + 1, volatilityPeriod);
    }

    private double computeMaSlope(List<Bar> bars, int idx, RegimeDetectorInput input) {
        double maNow = ma(bars, idx, input);
        double maOld = ma(bars, idx - maSlopeLookback, input);
        if (maOld <= 0) return 0;
        return (maNow - maOld) / maOld;
    }

    private double ma(List<Bar> bars, int idx, RegimeDetectorInput input) {
        int from = Math.max(0, idx - maPeriod + 1);
        int to = idx + 1;
        if (input != null && input.indicatorSource() != null) {
            return input.indicatorSource().smaAt(bars, maPeriod, idx);
        }
        return Indicators.sma(bars, from, to);
    }

    private MarketRegime slopeToRegime(double slope) {
        if (slope > maSlopeBullThreshold) return MarketRegime.BULL;
        if (slope < maSlopeBearThreshold) return MarketRegime.BEAR;
        return MarketRegime.SIDEWAYS;
    }

    private MarketRegime benchmarkRegime(List<Bar> benchmarkBars, int idx) {
        if (idx >= benchmarkBars.size() || idx < benchmarkMaPeriod) return MarketRegime.UNKNOWN;
        int from = Math.max(0, idx - benchmarkMaPeriod + 1);
        double ma = Indicators.sma(benchmarkBars, from, idx + 1);
        double price = benchmarkBars.get(idx).close();
        if (ma <= 0) return MarketRegime.UNKNOWN;
        double diff = (price - ma) / ma;
        if (diff > 0.01) return MarketRegime.BULL;
        if (diff < -0.01) return MarketRegime.BEAR;
        return MarketRegime.SIDEWAYS;
    }

    private static MarketRegime majorityRegime(MarketRegime a, MarketRegime b) {
        if (a == b) return a;
        if (a == MarketRegime.UNKNOWN) return b;
        if (b == MarketRegime.UNKNOWN) return a;
        // 충돌 시 SIDEWAYS로 완화
        if ((a == MarketRegime.BULL && b == MarketRegime.BEAR) || (a == MarketRegime.BEAR && b == MarketRegime.BULL)) {
            return MarketRegime.SIDEWAYS;
        }
        return a;
    }

    public static final class Builder {
        private int maPeriod = 20;
        private int maSlopeLookback = 5;
        private int volatilityPeriod = 14;
        private double volatilityThreshold = 0.03;
        private int benchmarkMaPeriod = 50;
        private double maSlopeBullThreshold = 0.005;
        private double maSlopeBearThreshold = -0.005;
        private double breadthBullThreshold = 1.2;
        private double breadthBearThreshold = 0.8;
        private boolean useBenchmark = true;
        private boolean useBreadth = true;

        public Builder maPeriod(int p) { maPeriod = p; return this; }
        public Builder maSlopeLookback(int n) { maSlopeLookback = n; return this; }
        public Builder volatilityPeriod(int p) { volatilityPeriod = p; return this; }
        public Builder volatilityThreshold(double t) { volatilityThreshold = t; return this; }
        public Builder benchmarkMaPeriod(int p) { benchmarkMaPeriod = p; return this; }
        public Builder maSlopeBullThreshold(double t) { maSlopeBullThreshold = t; return this; }
        public Builder maSlopeBearThreshold(double t) { maSlopeBearThreshold = t; return this; }
        public Builder breadthBullThreshold(double t) { breadthBullThreshold = t; return this; }
        public Builder breadthBearThreshold(double t) { breadthBearThreshold = t; return this; }
        public Builder useBenchmark(boolean u) { useBenchmark = u; return this; }
        public Builder useBreadth(boolean u) { useBreadth = u; return this; }

        public CompositeRegimeDetector build() {
            return new CompositeRegimeDetector(this);
        }
    }
}
