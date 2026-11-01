package backtest;

import backtest.engine.*;
import backtest.engine.report.MetricsCalculator;
import backtest.strategy.MaCrossoverStrategy;
import backtest.engine.report.PerformanceReport;
import backtest.engine.report.ReportGenerator;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 기관형 리포트 생성 예시.
 */
public class ReportDemo {

    public static void main(String[] args) {
        List<Bar> bars = createSampleBars(252);
        BacktestConfig config = BacktestConfig.defaults();
        Strategy strategy = new MaCrossoverStrategy(5, 20, 0.05, 0.15);

        BacktestEngine engine = new BacktestEngine(config);
        BacktestResult result = engine.run(strategy, bars);

        // BacktestResult에 bars가 포함되어 있음 (엔진이 자동 주입)
        PerformanceReport report = MetricsCalculator.fromResult(result);
        ReportGenerator generator = new ReportGenerator();

        System.out.println(generator.generate(report));

        System.out.println("\n--- Markdown ---\n");
        System.out.println(generator.generateMarkdown(report));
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
