package backtest;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.risk.*;
import backtest.strategy.MaCrossoverStrategy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 리스크 관리 엔진 사용 예시.
 */
public class RiskEngineDemo {

    public static void main(String[] args) {
        List<Bar> bars = createSampleBars(200);
        BacktestConfig config = BacktestConfig.defaults();

        RiskEngine riskEngine = new RiskEngine()
                .addRule(new PerSymbolLossLimitRule(500_000))
                .addRule(new DailyLossLimitRule(200_000))
                .addRule(new ConsecutiveLossLimitRule(3))
                .addRule(new VolatilitySpikeRule(0.03))
                .addRule(new RegimeFilterRule(MarketRegime.HIGH_VOLATILITY, MarketRegime.BEAR))
                .addRule(new PortfolioMddLimitRule(15.0, false))
                .addRule(new CircuitBreakerRule(5.0, 20.0))
                .regimeFilter(RegimeFilter.simple(20, 0.025))
                .volatilityLookback(20);

        BacktestEngine engine = new BacktestEngine(config);
        Strategy strategy = new MaCrossoverStrategy(5, 20, 0.05, 0.15);

        BacktestResult result = engine.run(strategy, bars, new IndicatorService(), null, null, riskEngine);

        System.out.println("=== 리스크 관리 적용 결과 ===");
        System.out.println("수익률: " + result.metrics().totalReturnPct() + "%");
        System.out.println("MDD: " + result.metrics().maxDrawdownPct() + "%");
        System.out.println("거래 수: " + result.trades().size());
        System.out.println("서킷 브레이커 발동: " + riskEngine.isCircuitBreakerTripped());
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
