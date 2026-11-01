package backtest;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.regime.*;
import backtest.strategy.MaCrossoverStrategy;
import backtest.strategy.RsiOversoldStrategy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 시장 레짐 필터 + 전략 선택 데모.
 * - 상승장: 추세추종(MaCrossover)
 * - 횡보장: 평균회귀(RsiOversold)
 * - 하락장/고변동: 현금 유지
 */
public class RegimeDemo {

    public static void main(String[] args) {
        List<Bar> bars = createSampleBars(300);
        BacktestConfig config = BacktestConfig.defaults();
        IndicatorService indicatorService = new IndicatorService();

        // 추세추종 / 평균회귀 / 현금(fallback)
        Strategy trendStrategy = new MaCrossoverStrategy(5, 20, 0.05, 0.15);
        Strategy meanReversionStrategy = new RsiOversoldStrategy(30, 70, 0.05, 0.15);
        Strategy fallback = new HoldStrategy();

        RegimeDetector detector = CompositeRegimeDetector.builder()
                .maPeriod(20)
                .maSlopeLookback(5)
                .volatilityThreshold(0.03)
                .useBenchmark(false)
                .useBreadth(false)
                .build();

        RegimeDetectorInput input = new RegimeDetectorInput(
                null, 1.0,
                new IndicatorServiceAdapter(indicatorService)
        );

        StrategySelector selector = StrategySelector.defaultMapping(
                trendStrategy, meanReversionStrategy, null, fallback
        );

        Strategy regimeAwareStrategy = StrategySelector.wrap(detector, selector, input, fallback);

        BacktestEngine engine = new BacktestEngine(config);
        BacktestResult result = engine.run(regimeAwareStrategy, bars, indicatorService);

        System.out.println("=== 레짐 필터 적용 결과 ===");
        System.out.println("수익률: " + result.metrics().totalReturnPct() + "%");
        System.out.println("MDD: " + result.metrics().maxDrawdownPct() + "%");
        System.out.println("거래 수: " + result.trades().size());
    }

    /** 항상 HOLD (현금 유지) */
    private static class HoldStrategy implements Strategy {
        @Override
        public StrategySignal getSignal(StrategyContext ctx) {
            return new StrategySignal(Signal.HOLD);
        }
    }

    private static List<Bar> createSampleBars(int count) {
        List<Bar> bars = new ArrayList<>();
        LocalDateTime base = LocalDateTime.of(2024, 1, 1, 9, 0);
        double price = 100;
        for (int i = 0; i < count; i++) {
            double change = (Math.random() - 0.48) * 2;
            double open = price;
            price = price * (1 + change / 100);
            double high = Math.max(open, price) * 1.01;
            double low = Math.min(open, price) * 0.99;
            bars.add(new Bar(base.plusDays(i), open, high, low, price, 1_000_000));
        }
        return bars;
    }
}
