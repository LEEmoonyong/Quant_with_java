package backtest;

import backtest.engine.Bar;
import backtest.engine.data.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * MarketDataContext 사용 예시.
 */
public class MarketDataDemo {

    public static void main(String[] args) {
        List<Bar> bars = createSampleBars(100);

        // 배당
        var dividend = new CorporateAction.Dividend(
                "AAPL", LocalDateTime.of(2024, 3, 15, 9, 0),
                LocalDateTime.of(2024, 4, 1, 9, 0), 0.24, "USD");

        // 액면분할 2-for-1
        var split = new CorporateAction.StockSplit(
                "AAPL", LocalDateTime.of(2024, 6, 10, 9, 0), 2.0);

        // 거래정지 (bar 30 부근 = 2024-01-31)
        var halt = new MarketEvent.TradingHalt(
                "AAPL", LocalDateTime.of(2024, 1, 31, 9, 0),
                LocalDateTime.of(2024, 1, 31, 15, 0), "news pending");

        // 상장폐지 (마지막 바)
        var delist = new MarketEvent.Delisting(
                "AAPL", bars.get(bars.size() - 1).timestamp(), "acquisition");

        // 종목 교체
        var symbolChange = new MarketEvent.SymbolChange(
                "OLD", "NEW", LocalDateTime.of(2024, 7, 1, 9, 0));

        // 결측 구간 (10~15번 바)
        var gap = MissingDataGap.of(10, 15, MissingDataGap.GapHandling.FILL_PREVIOUS_CLOSE);

        MarketDataContext ctx = MarketDataContext.builder()
                .bars(bars)
                .symbol("AAPL")
                .corporateActions(List.of(dividend, split))
                .marketEvents(List.of(halt, delist))
                .gaps(List.of(gap))
                .build();

        System.out.println("Dividend at bar 20: " + ctx.dividendAt(20));
        System.out.println("Split at bar 50: " + ctx.splitAt(50));
        System.out.println("Halted at bar 30: " + ctx.isHaltedAt(30));
        System.out.println("Delisting bar 99: " + ctx.isDelistingBar(99));
        System.out.println("Resolved bars count: " + ctx.resolvedBarsExcludingSkips(MissingDataGap.GapHandling.FILL_PREVIOUS_CLOSE).size());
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
