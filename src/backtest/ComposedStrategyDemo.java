package backtest;

import backtest.engine.*;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.sizing.AtrBasedSizing;
import backtest.rule.*;
import backtest.engine.rule.ExitRule;
import backtest.engine.rule.Filter;
import backtest.engine.rule.OrExitRule;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 조립형 전략(ComposedStrategy) 데모.
 * 예1: 20일 돌파 + 거래량 필터 + 200일선 위
 * 예2: RSI 과매도 + 추세 필터 + ATR 손절
 * 예3: MA 크로스오버 + 거래량 필터
 */
public class ComposedStrategyDemo {

    public static void main(String[] args) {
        List<Bar> bars = createSampleBars();

        BacktestConfig config = BacktestConfig.defaults();
        BacktestEngine engine = new BacktestEngine(config);
        IndicatorService indicatorService = new IndicatorService();

        // 예1: 20일 돌파 + 거래량 필터(1.2배) + 200일선 위
        Strategy strategy1 = ComposedStrategy.builder()
                .entryRule(new BreakoutEntryRule(20))
                .exitRule(new BreakoutExitRule(20))
                .filter(new VolumeFilter(20, 1.2))
                .filter(new AboveMaFilter(200))
                .stopLossPct(0.05)
                .takeProfitPct(0.15)
                .name("Breakout+Volume+AboveMA200")
                .build();

        BacktestResult r1 = engine.run(strategy1, bars, indicatorService);
        System.out.println("=== 예1: 20일 돌파 + 거래량 필터 + 200일선 위 ===");
        printResult(r1);

        // 예2: RSI 과매도 + 추세 필터(50일선 위) + ATR 손절 OR RSI 과매수
        Strategy strategy2 = ComposedStrategy.builder()
                .entryRule(new RsiOversoldEntryRule(30, 70))
                .exitRule(new OrExitRule(
                        new RsiOverboughtExitRule(70),
                        new AtrStopLossExitRule(2.0)
                ))
                .filter(new AboveMaFilter(50))
                .stopLossPct(0.05)
                .takeProfitPct(0.10)
                .sizingStrategy(AtrBasedSizing.of(0.01, 2.0, 14))
                .name("RSI+TrendFilter+ATRStop")
                .build();

        BacktestResult r2 = engine.run(strategy2, bars, indicatorService);
        System.out.println("\n=== 예2: RSI 과매도 + 추세 필터 + ATR 사이징 ===");
        printResult(r2);

        // 예3: MA 크로스오버 + 거래량 필터
        Strategy strategy3 = ComposedStrategy.builder()
                .entryRule(new MaCrossoverEntryRule(5, 20))
                .exitRule(new MaCrossoverExitRule(5, 20))
                .filter(new VolumeFilter(20, 1.0))
                .stopLossPct(0.05)
                .takeProfitPct(0.15)
                .name("MaCrossover+VolumeFilter")
                .build();

        BacktestResult r3 = engine.run(strategy3, bars, indicatorService);
        System.out.println("\n=== 예3: MA 크로스오버 + 거래량 필터 ===");
        printResult(r3);
    }

    private static void printResult(BacktestResult r) {
        var m = r.metrics();
        System.out.printf("수익률: %.2f%% | MDD: %.2f%% | 거래: %d | 승률: %.1f%%%n",
                m.totalReturnPct(), m.maxDrawdownPct(), m.totalTrades(), m.winRatePct());
    }

    private static List<Bar> createSampleBars() {
        List<Bar> bars = new ArrayList<>();
        LocalDateTime base = LocalDateTime.of(2024, 1, 1, 9, 0);
        double price = 100;
        for (int i = 0; i < 300; i++) {
            double change = (Math.random() - 0.48) * 2;
            double open = price;
            price = price * (1 + change / 100);
            double high = Math.max(open, price) * 1.01;
            double low = Math.min(open, price) * 0.99;
            bars.add(new Bar(base.plusDays(i), open, high, low, price, 1_000_000 + (long) (Math.random() * 500_000)));
        }
        return bars;
    }
}
