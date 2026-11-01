package backtest;

import backtest.engine.*;
import backtest.engine.event.EventBus;
import backtest.engine.event.*;
import backtest.strategy.MaCrossoverStrategy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 이벤트 기반 백테스트 엔진 사용 예시.
 */
public class EventDrivenBacktestDemo {

    public static void main(String[] args) {
        List<Bar> bars = createSampleBars(100);
        BacktestConfig config = BacktestConfig.defaults();
        Strategy strategy = new MaCrossoverStrategy(5, 20, 0.05, 0.15);

        EventBus eventBus = new EventBus();

        // 리스너 등록
        AtomicInteger barCount = new AtomicInteger(0);
        AtomicInteger signalCount = new AtomicInteger(0);
        AtomicInteger orderCount = new AtomicInteger(0);
        AtomicInteger positionOpenCount = new AtomicInteger(0);
        AtomicInteger positionCloseCount = new AtomicInteger(0);

        eventBus.subscribe(OnBarEvent.class, e -> barCount.incrementAndGet());
        eventBus.subscribe(OnSignalEvent.class, e -> signalCount.incrementAndGet());
        eventBus.subscribe(OnOrderSubmittedEvent.class, e -> orderCount.addAndGet(1));
        eventBus.subscribe(OnPositionOpenedEvent.class, e -> positionOpenCount.incrementAndGet());
        eventBus.subscribe(OnPositionClosedEvent.class, e -> positionCloseCount.incrementAndGet());

        eventBus.subscribe(OnBacktestFinishedEvent.class, e -> {
            System.out.println("=== OnBacktestFinished ===");
            System.out.println("Total Return: " + e.result().metrics().totalReturnPct() + "%");
            System.out.println("Trades: " + e.result().trades().size());
        });

        EventDrivenBacktestEngine engine = new EventDrivenBacktestEngine(config, eventBus);
        BacktestResult result = engine.run(strategy, bars);

        System.out.println("=== 이벤트 카운트 ===");
        System.out.println("OnBar: " + barCount.get());
        System.out.println("OnSignal: " + signalCount.get());
        System.out.println("OnOrderSubmitted: " + orderCount.get());
        System.out.println("OnPositionOpened: " + positionOpenCount.get());
        System.out.println("OnPositionClosed: " + positionCloseCount.get());

        System.out.println("\n=== 결과 ===");
        System.out.println("수익률: " + result.metrics().totalReturnPct() + "%");
        System.out.println("MDD: " + result.metrics().maxDrawdownPct() + "%");
        System.out.println("거래 수: " + result.trades().size());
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
