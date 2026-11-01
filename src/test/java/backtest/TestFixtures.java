package backtest;

import backtest.engine.BacktestConfig;
import backtest.engine.Bar;
import backtest.engine.Order;
import backtest.engine.Position;
import backtest.engine.PositionSide;
import backtest.engine.bias.BiasPreventionConfig;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class TestFixtures {

    private TestFixtures() {}

    public static LocalDateTime baseTime() {
        return LocalDateTime.of(2024, 1, 1, 9, 0);
    }

    public static List<Bar> createBars(int count, double startPrice) {
        if (count <= 0) throw new IllegalArgumentException("count must be > 0");
        if (startPrice <= 0) throw new IllegalArgumentException("startPrice must be > 0");

        List<Bar> bars = new ArrayList<>(count);
        LocalDateTime t = baseTime();
        double price = startPrice;
        for (int i = 0; i < count; i++) {
            double open = price;
            double close = price;
            double high = price;
            double low = price;
            long volume = 1_000_000L;
            bars.add(new Bar(t.plusDays(i), open, high, low, close, volume));
        }
        return bars;
    }

    public static List<Bar> createBarsFromCloses(double... closes) {
        if (closes == null || closes.length == 0) throw new IllegalArgumentException("closes required");
        List<Bar> bars = new ArrayList<>(closes.length);
        LocalDateTime t = baseTime();
        for (int i = 0; i < closes.length; i++) {
            double c = closes[i];
            double o = c;
            double h = c;
            double l = c;
            bars.add(new Bar(t.plusDays(i), o, h, l, c, 1_000_000L));
        }
        return bars;
    }

    public static List<Bar> createBarsFromOhlc(double[] open, double[] high, double[] low, double[] close) {
        if (open == null || high == null || low == null || close == null) {
            throw new IllegalArgumentException("ohlc arrays required");
        }
        if (open.length == 0 || open.length != high.length || open.length != low.length || open.length != close.length) {
            throw new IllegalArgumentException("ohlc arrays must have same non-zero length");
        }
        List<Bar> bars = new ArrayList<>(open.length);
        LocalDateTime t = baseTime();
        for (int i = 0; i < open.length; i++) {
            bars.add(new Bar(t.plusDays(i), open[i], high[i], low[i], close[i], 1_000_000L));
        }
        return bars;
    }

    public static BacktestConfig defaultConfig() {
        return new BacktestConfig(10_000_000, 0.001, 0.0005);
    }

    public static BacktestConfig config(double initialCapital, double feeRate, double slippageRate) {
        return new BacktestConfig(initialCapital, feeRate, slippageRate, 0, 1.0, 0.8, 1.0, 0.05, 0.02, 0, null, null,
                BiasPreventionConfig.legacy(), null, null);
    }

    public static Order entryOrderLong(double qty, double price) {
        return new Order(Order.OrderType.BUY, qty, price, price, 0, baseTime(), false);
    }

    public static Order entryOrderShort(double qty, double price) {
        return new Order(Order.OrderType.SELL, qty, price, price, 0, baseTime(), true);
    }

    public static Position longPosition(double qty, double entryPrice) {
        return new Position(PositionSide.LONG, qty, entryPrice, baseTime(), entryOrderLong(qty, entryPrice), null, null, 0, null);
    }

    public static Position shortPosition(double qty, double entryPrice) {
        return new Position(PositionSide.SHORT, qty, entryPrice, baseTime(), entryOrderShort(qty, entryPrice), null, null, 0, null);
    }
}

