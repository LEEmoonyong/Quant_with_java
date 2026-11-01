package backtest;

import backtest.api.service.StrategyFactory;
import backtest.engine.Bar;
import backtest.engine.BacktestConfig;
import backtest.walkforward.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Walk-Forward 검증 사용 예시.
 */
public class WalkForwardDemo {

    public static void main(String[] args) {
        List<Bar> bars = createSampleBars(500);
        BacktestConfig config = BacktestConfig.defaults();

        WalkForwardConfig wfConfig = WalkForwardConfig.builder()
                .rolling()
                .trainSize(100)
                .validationSize(50)
                .stepSize(50)
                .build();

        ParamGrid paramGrid = ParamGrid.builder()
                .add("shortPeriod", 5, 10)
                .add("longPeriod", 20, 30)
                .add("stopLossPct", 0.05)
                .add("takeProfitPct", 0.15)
                .build();

        WalkForwardRunner runner = new WalkForwardRunner(config, wfConfig, StrategyFactory::create);
        WalkForwardReport report = runner.run("MA_CROSSOVER", paramGrid, bars);

        System.out.println("=== Walk-Forward 검증 리포트 ===");
        System.out.println("전략: " + report.strategyType());
        System.out.println("윈도우: " + report.config().windowType());
        System.out.println("구간 수: " + report.periodCount());
        System.out.println("평균 검증 수익률: " + String.format("%.2f%%", report.averageValidationReturn()));
        System.out.println("평균 검증 샤프: " + String.format("%.2f", report.averageValidationSharpe()));
        System.out.println("평균 검증 MDD: " + String.format("%.2f%%", report.averageValidationMaxDrawdown()));
        System.out.println("총 검증 거래 수: " + report.totalValidationTrades());

        System.out.println("\n--- 구간별 상세 ---");
        for (int i = 0; i < report.validationResults().size(); i++) {
            ValidationResult vr = report.validationResults().get(i);
            System.out.printf("Period %d | Params: %s | 수익률: %.2f%% | 샤프: %.2f | 거래: %d%n",
                    i, vr.paramsUsed(), vr.validationMetrics().totalReturnPct(),
                    vr.validationMetrics().sharpeRatio(), vr.validationMetrics().totalTrades());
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
