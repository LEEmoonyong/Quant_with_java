package backtest;

import backtest.engine.*;
import backtest.engine.strategy.StrategyAdapter;
import backtest.rule.MaCrossoverStrategyDefinition;
import backtest.service.CompareResult;
import backtest.service.StrategyComparisonService;
import backtest.service.StrategyResult;
import backtest.strategy.BreakoutStrategy;
import backtest.strategy.MaCrossoverStrategy;
import backtest.strategy.RsiOversoldStrategy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 백테스트 엔진 사용 예시.
 * MaCrossover, RsiOversold, Breakout 전략을 비교 실행한다.
 */
public class BacktestDemo {

    public static void main(String[] args) {
        List<Bar> bars = createSampleBars();
        BacktestConfig config = BacktestConfig.defaults();

        List<Strategy> strategies = List.of(
                new MaCrossoverStrategy(5, 20, 0.05, 0.15),
                new StrategyAdapter(MaCrossoverStrategyDefinition.create(5, 20, 0.05, 0.15, 50)),  // 새 구조 (추세필터 50일)
                new RsiOversoldStrategy(0.05, 0.10),
                new BreakoutStrategy(20, 0.05, 0.15)
        );

        StrategyComparisonService comparisonService = new StrategyComparisonService(config);
        List<CompareResult> compareResults = comparisonService.compare(strategies, bars);
        List<StrategyResult> results = compareResults.stream().map(CompareResult::toStrategyResult).toList();

        System.out.println("--- 전략별 성과 (수익률 정렬) ---");
        List<StrategyResult> byReturn = StrategyComparisonService.sortByTotalReturn(results);
        for (StrategyResult r : byReturn) {
            printResult(r);
        }

        System.out.println("\n--- 전략별 성과 (샤프 비율 정렬) ---");
        List<StrategyResult> bySharpe = StrategyComparisonService.sortBySharpeRatio(results);
        for (StrategyResult r : bySharpe) {
            printResult(r);
        }

        System.out.println("\n--- 전략별 성과 (복합 점수 정렬) ---");
        List<StrategyResult> byScore = StrategyComparisonService.sortByScore(results);
        for (StrategyResult r : byScore) {
            printResult(r);
        }
    }

    private static void printResult(StrategyResult r) {
        System.out.printf("%s | 수익률: %.2f%% | MDD: %.2f%% | 승률: %.2f%% | 샤프: %.2f | 거래: %d%n",
                r.strategyName(), r.totalReturn(), r.maxDrawdown(), r.winRate(), r.sharpeRatio(), r.tradeCount());
    }

    private static List<Bar> createSampleBars() {
        List<Bar> bars = new ArrayList<>();
        LocalDateTime base = LocalDateTime.of(2024, 1, 1, 9, 0);
        double price = 100;

        for (int i = 0; i < 200; i++) {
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
