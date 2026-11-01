package backtest;

import backtest.engine.*;
import backtest.engine.report.BenchmarkAnalyzer;
import backtest.engine.report.ChartDataPoint;
import backtest.engine.report.ComparativePerformanceReport;
import backtest.engine.report.ReportGenerator;
import backtest.strategy.MaCrossoverStrategy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 벤치마크 대비 성과 분석 예시.
 */
public class BenchmarkDemo {

    public static void main(String[] args) {
        List<Bar> bars = createSampleBars(252);
        BacktestConfig config = BacktestConfig.defaults();
        Strategy strategy = new MaCrossoverStrategy(5, 20, 0.05, 0.15);

        BacktestEngine engine = new BacktestEngine(config);
        BacktestResult result = engine.run(strategy, bars);

        // 벤치마크: Buy & Hold (바 종가 수익률)
        List<Double> benchmarkReturns = new ArrayList<>();
        for (int i = 1; i < bars.size(); i++) {
            double prev = bars.get(i - 1).close();
            double curr = bars.get(i).close();
            if (prev > 0) benchmarkReturns.add((curr - prev) / prev);
        }

        ComparativePerformanceReport report = BenchmarkAnalyzer.analyze(
                result, benchmarkReturns);

        ReportGenerator gen = new ReportGenerator();
        System.out.println(gen.generateComparative(report));

        System.out.println("\n--- 차트 데이터 (JSON 형태로 내보내기 용) ---");
        for (int i = 0; i < Math.min(3, report.chartData().size()); i++) {
            ChartDataPoint p = report.chartData().get(i);
            System.out.printf("{ \"ts\": \"%s\", \"strategy\": %.2f, \"benchmark\": %.2f }%n",
                    p.timestamp(), p.strategyCumulativeReturnPct(), p.benchmarkCumulativeReturnPct());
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
