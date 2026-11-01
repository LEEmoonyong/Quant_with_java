package backtest;

import backtest.engine.*;
import backtest.engine.event.EventBus;
import backtest.engine.log.BacktestLogCollector;
import backtest.engine.log.LogExporter;
import backtest.strategy.MaCrossoverStrategy;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 디버그 로그 수집 및 CSV/JSON 내보내기 예시.
 */
public class LogExportDemo {

    public static void main(String[] args) throws Exception {
        List<Bar> bars = createSampleBars(50);
        BacktestConfig config = BacktestConfig.defaults();
        Strategy strategy = new MaCrossoverStrategy(5, 20, 0.05, 0.15);

        EventBus eventBus = new EventBus();
        BacktestLogCollector collector = new BacktestLogCollector(strategy.name());
        collector.attach(eventBus);

        EventDrivenBacktestEngine engine = new EventDrivenBacktestEngine(config, eventBus);
        BacktestResult result = engine.run(strategy, bars);

        var log = collector.getLog();

        // CSV 내보내기
        Path csvDir = Path.of("build/debug_logs");
        LogExporter.exportCsv(log, csvDir);
        System.out.println("CSV exported to " + csvDir);

        // JSON 내보내기
        Path jsonPath = Path.of("build/debug_logs/" + strategy.name().replaceAll("[^a-zA-Z0-9]", "_") + ".json");
        LogExporter.exportJson(log, jsonPath);
        System.out.println("JSON exported to " + jsonPath);

        System.out.println("\n=== 요약 ===");
        System.out.println("Signal logs: " + log.signalLogs().size());
        System.out.println("Decision traces: " + log.decisionTraces().size());
        System.out.println("Execution traces: " + log.executionTraces().size());
        System.out.println("Trade logs: " + log.tradeLogs().size());
        System.out.println("Order rejections: " + log.orderRejectionLogs().size());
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
