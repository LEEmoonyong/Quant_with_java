# BacktestEngine 전체 설계 - Spring Boot 웹 백테스트 플랫폼

## 1. 패키지 구조

```
backtest.engine/
├── Bar.java              # OHLCV 시계열 단일 봉
├── Signal.java           # BUY / SELL / HOLD
├── Strategy.java         # 전략 인터페이스
├── StrategyContext.java  # 전략 컨텍스트
├── StrategySignal.java   # 매매 신호 + 손절/익절
├── Order.java            # 체결된 주문
├── Position.java         # 보유 포지션
├── Trade.java            # 완료된 거래
├── PerformanceMetrics.java  # 성과 지표
├── BacktestConfig.java   # 백테스트 설정
├── BacktestResult.java   # 백테스트 결과
└── BacktestEngine.java   # 메인 엔진
```

---

## 2. 클래스 관계도

```
Bar ─────────────────┐
                     │
StrategyContext ◄────┼── List<Bar>, currentIndex, Position, cash, equity
                     │
Strategy.getSignal(ctx) ──► StrategySignal (BUY/SELL/HOLD + SL/TP)
                     │
                     ▼
BacktestEngine.run() ──► Order ──► Position (매수 시)
                     │
                     │   Position + 매도 신호 ──► Order + Trade
                     │
                     ▼
BacktestResult (List<Trade>, List<Order>, equityCurve, PerformanceMetrics)
```

---

## 3. 전체 Java 코드

### Bar.java

```java
package backtest.engine;

import java.time.LocalDateTime;

/**
 * OHLCV 시계열 데이터의 단일 봉.
 */
public record Bar(
        LocalDateTime timestamp,
        double open,
        double high,
        double low,
        double close,
        long volume
) {
    public Bar {
        if (open < 0 || high < 0 || low < 0 || close < 0 || volume < 0) {
            throw new IllegalArgumentException("OHLCV 값은 0 이상이어야 합니다.");
        }
    }
}
```

---

### Signal.java

```java
package backtest.engine;

public enum Signal {
    BUY, SELL, HOLD
}
```

---

### Strategy.java

```java
package backtest.engine;

/**
 * 전략 인터페이스.
 * OHLCV 시계열과 포지션 상태를 받아 매매 신호를 반환한다.
 */
public interface Strategy {

    StrategySignal getSignal(StrategyContext ctx);

    default String name() {
        return this.getClass().getSimpleName();
    }
}
```

---

### StrategyContext.java

```java
package backtest.engine;

import java.util.List;

/**
 * 전략에 전달되는 컨텍스트.
 */
public record StrategyContext(
        List<Bar> bars,
        int currentIndex,
        Position position,
        double cash,
        double equity
) {
    public Bar currentBar() {
        return bars.get(currentIndex);
    }

    public double currentPrice() {
        return currentBar().close();
    }

    public boolean hasPosition() {
        return position != null;
    }
}
```

---

### StrategySignal.java

```java
package backtest.engine;

/**
 * 매매 신호 + 손절/익절/포지션 비율.
 */
public record StrategySignal(
        Signal signal,
        Double stopLossPct,
        Double takeProfitPct,
        Double positionSizePct
) {
    public StrategySignal(Signal signal) {
        this(signal, null, null, 0.99);
    }

    public StrategySignal(Signal signal, Double stopLossPct, Double takeProfitPct) {
        this(signal, stopLossPct, takeProfitPct, 0.99);
    }

    public boolean hasStopLoss() {
        return stopLossPct != null && stopLossPct > 0;
    }

    public boolean hasTakeProfit() {
        return takeProfitPct != null && takeProfitPct > 0;
    }
}
```

---

### Order.java

```java
package backtest.engine;

import java.time.LocalDateTime;

/**
 * 체결된 주문.
 */
public record Order(
        OrderType type,
        double quantity,
        double price,
        double executedPrice,
        double fee,
        LocalDateTime timestamp
) {
    public Order {
        if (quantity <= 0 || price <= 0 || executedPrice <= 0 || fee < 0) {
            throw new IllegalArgumentException("잘못된 주문 파라미터입니다.");
        }
    }

    public double getAmount() {
        return quantity * executedPrice;
    }

    public enum OrderType { BUY, SELL }
}
```

---

### Position.java

```java
package backtest.engine;

import java.time.LocalDateTime;

/**
 * 보유 포지션.
 */
public class Position {

    private final double quantity;
    private final double entryPrice;
    private final LocalDateTime entryTime;
    private final Order entryOrder;
    private final Double stopLossPrice;
    private final Double takeProfitPrice;

    public Position(double quantity, double entryPrice, LocalDateTime entryTime, Order entryOrder) {
        this(quantity, entryPrice, entryTime, entryOrder, null, null);
    }

    public Position(double quantity, double entryPrice, LocalDateTime entryTime, Order entryOrder,
                    Double stopLossPrice, Double takeProfitPrice) {
        if (quantity <= 0 || entryPrice <= 0) {
            throw new IllegalArgumentException("수량과 진입가는 0보다 커야 합니다.");
        }
        this.quantity = quantity;
        this.entryPrice = entryPrice;
        this.entryTime = entryTime;
        this.entryOrder = entryOrder;
        this.stopLossPrice = stopLossPrice;
        this.takeProfitPrice = takeProfitPrice;
    }

    public double getQuantity() { return quantity; }
    public double getEntryPrice() { return entryPrice; }
    public LocalDateTime getEntryTime() { return entryTime; }
    public Order getEntryOrder() { return entryOrder; }
    public Double getStopLossPrice() { return stopLossPrice; }
    public Double getTakeProfitPrice() { return takeProfitPrice; }

    public boolean hasStopLoss() { return stopLossPrice != null; }
    public boolean hasTakeProfit() { return takeProfitPrice != null; }

    public boolean isStopLossHit(double barLow) {
        return hasStopLoss() && barLow <= stopLossPrice;
    }

    public boolean isTakeProfitHit(double barHigh) {
        return hasTakeProfit() && barHigh >= takeProfitPrice;
    }
}
```

---

### Trade.java

```java
package backtest.engine;

import java.time.LocalDateTime;

/**
 * 완료된 round-trip 거래 (진입 → 청산).
 */
public record Trade(
        Order entryOrder,
        Order exitOrder,
        double quantity,
        double pnl,
        double returnPct,
        LocalDateTime entryTime,
        LocalDateTime exitTime
) {
    public Trade {
        if (quantity <= 0) throw new IllegalArgumentException("수량은 0보다 커야 합니다.");
    }

    public boolean isWinner() {
        return pnl > 0;
    }
}
```

---

### PerformanceMetrics.java

```java
package backtest.engine;

import java.util.List;

/**
 * 백테스트 성과 지표.
 */
public record PerformanceMetrics(
        double totalReturnPct,
        double maxDrawdownPct,
        double winRatePct,
        int totalTrades,
        int winningTrades,
        int losingTrades,
        double totalFees,
        double profitFactor,
        double sharpeRatio
) {
    public static PerformanceMetrics from(List<Trade> trades, List<Double> equityCurve, double initialCapital) {
        if (equityCurve == null || equityCurve.isEmpty()) {
            throw new IllegalArgumentException("자산 곡선이 비어있습니다.");
        }

        double finalCapital = equityCurve.get(equityCurve.size() - 1);
        double totalReturnPct = ((finalCapital - initialCapital) / initialCapital) * 100.0;
        double maxDrawdownPct = calcMaxDrawdown(equityCurve);

        int totalTrades = trades.size();
        long winningTrades = trades.stream().filter(Trade::isWinner).count();
        int losingTrades = totalTrades - (int) winningTrades;
        double winRatePct = totalTrades > 0 ? ((double) winningTrades / totalTrades) * 100.0 : 0.0;

        double totalFees = trades.stream()
                .mapToDouble(t -> t.entryOrder().fee() + t.exitOrder().fee())
                .sum();

        double grossProfit = trades.stream().filter(Trade::isWinner).mapToDouble(Trade::pnl).sum();
        double grossLoss = Math.abs(trades.stream().filter(t -> !t.isWinner()).mapToDouble(Trade::pnl).sum());
        double profitFactor = grossLoss > 0 ? grossProfit / grossLoss : (grossProfit > 0 ? Double.POSITIVE_INFINITY : 0);

        double sharpeRatio = calcSharpe(equityCurve);

        return new PerformanceMetrics(
                totalReturnPct, maxDrawdownPct, winRatePct,
                totalTrades, (int) winningTrades, losingTrades,
                totalFees, profitFactor, sharpeRatio
        );
    }

    private static double calcMaxDrawdown(List<Double> equity) {
        double peak = equity.get(0);
        double maxDd = 0;
        for (double e : equity) {
            if (e > peak) peak = e;
            double dd = peak > 0 ? ((peak - e) / peak) * 100.0 : 0;
            if (dd > maxDd) maxDd = dd;
        }
        return maxDd;
    }

    private static double calcSharpe(List<Double> equity) {
        if (equity == null || equity.size() < 2) return 0;
        int n = equity.size() - 1;
        double sum = 0;
        for (int i = 1; i < equity.size(); i++) {
            double prev = equity.get(i - 1);
            if (prev <= 0) continue;
            sum += (equity.get(i) - prev) / prev;
        }
        double mean = sum / n;
        double var = 0;
        for (int i = 1; i < equity.size(); i++) {
            double prev = equity.get(i - 1);
            if (prev <= 0) continue;
            double r = (equity.get(i) - prev) / prev;
            var += (r - mean) * (r - mean);
        }
        double std = n > 0 ? Math.sqrt(var / n) : 0;
        return std <= 0 ? 0 : (mean / std) * Math.sqrt(252);
    }
}
```

---

### BacktestConfig.java

```java
package backtest.engine;

public record BacktestConfig(
        double initialCapital,
        double feeRate,
        double slippageRate
) {
    public BacktestConfig {
        if (initialCapital <= 0 || feeRate < 0 || slippageRate < 0) {
            throw new IllegalArgumentException("잘못된 설정값입니다.");
        }
    }

    public static BacktestConfig defaults() {
        return new BacktestConfig(10_000_000, 0.001, 0.0005);
    }
}
```

---

### BacktestResult.java

```java
package backtest.engine;

import java.util.Collections;
import java.util.List;

public record BacktestResult(
        List<Trade> trades,
        List<Order> orders,
        List<Double> equityCurve,
        PerformanceMetrics metrics,
        BacktestConfig config
) {
    public BacktestResult {
        trades = trades != null ? List.copyOf(trades) : Collections.emptyList();
        orders = orders != null ? List.copyOf(orders) : Collections.emptyList();
        equityCurve = equityCurve != null ? List.copyOf(equityCurve) : Collections.emptyList();
    }
}
```

---

### BacktestEngine.java

```java
package backtest.engine;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * OHLCV 시계열 기반 백테스트 엔진.
 * 전략 실행, 주문 체결, 거래 기록, 성과 계산을 수행한다.
 */
public class BacktestEngine {

    private final BacktestConfig config;

    public BacktestEngine(BacktestConfig config) {
        this.config = config;
    }

    /**
     * 전략과 OHLCV 데이터로 백테스트 실행.
     */
    public BacktestResult run(Strategy strategy, List<Bar> bars) {
        if (bars == null || bars.size() < 2) {
            throw new IllegalArgumentException("데이터는 최소 2개 이상이어야 합니다.");
        }

        List<Trade> trades = new ArrayList<>();
        List<Order> orders = new ArrayList<>();
        List<Double> equityCurve = new ArrayList<>();

        double cash = config.initialCapital();
        Position position = null;
        double feeRate = config.feeRate();
        double slippageRate = config.slippageRate();

        equityCurve.add(cash);

        for (int i = 1; i < bars.size(); i++) {
            Bar bar = bars.get(i);
            double equity = cash;
            if (position != null) {
                equity += position.getQuantity() * bar.close();
            }

            StrategyContext ctx = new StrategyContext(bars, i, position, cash, equity);

            if (position != null) {
                boolean exitSl = position.isStopLossHit(bar.low());
                boolean exitTp = position.isTakeProfitHit(bar.high());
                if (exitSl || exitTp) {
                    double exitPrice = exitSl
                            ? (position.getStopLossPrice() != null ? position.getStopLossPrice() : bar.close())
                            : (position.getTakeProfitPrice() != null ? position.getTakeProfitPrice() : bar.close());
                    double net = executeSell(position, exitPrice, bar.timestamp(), feeRate, slippageRate, orders, trades);
                    cash += net;
                    position = null;
                } else {
                    StrategySignal sig = strategy.getSignal(ctx);
                    if (sig.signal() == Signal.SELL) {
                        double net = executeSell(position, bar.close(), bar.timestamp(), feeRate, slippageRate, orders, trades);
                        cash += net;
                        position = null;
                    }
                }
            } else {
                StrategySignal sig = strategy.getSignal(ctx);
                if (sig.signal() == Signal.BUY) {
                    double posPct = sig.positionSizePct() != null ? sig.positionSizePct() : 0.99;
                    double available = cash * posPct;
                    double maxQty = Math.floor(available / bar.close());

                    if (maxQty > 0) {
                        double execPrice = applySlippage(bar.close(), Order.OrderType.BUY, slippageRate);
                        double fee = maxQty * execPrice * feeRate;
                        double cost = maxQty * execPrice + fee;

                        if (cost <= cash) {
                            Order order = new Order(Order.OrderType.BUY, maxQty, bar.close(), execPrice, fee, bar.timestamp());
                            orders.add(order);

                            Double sl = sig.hasStopLoss() ? execPrice * (1 - sig.stopLossPct()) : null;
                            Double tp = sig.hasTakeProfit() ? execPrice * (1 + sig.takeProfitPct()) : null;
                            position = new Position(maxQty, execPrice, bar.timestamp(), order, sl, tp);
                            cash -= cost;
                        }
                    }
                }
            }

            equity = cash;
            if (position != null) {
                equity += position.getQuantity() * bar.close();
            }
            equityCurve.add(equity);
        }

        PerformanceMetrics metrics = PerformanceMetrics.from(trades, equityCurve, config.initialCapital());
        return new BacktestResult(trades, orders, equityCurve, metrics, config);
    }

    private double executeSell(Position pos, double price, LocalDateTime ts,
                              double feeRate, double slippageRate,
                              List<Order> orders, List<Trade> trades) {
        double execPrice = applySlippage(price, Order.OrderType.SELL, slippageRate);
        double proceeds = pos.getQuantity() * execPrice;
        double fee = proceeds * feeRate;
        double net = proceeds - fee;

        Order order = new Order(Order.OrderType.SELL, pos.getQuantity(), price, execPrice, fee, ts);
        orders.add(order);

        double pnl = net - (pos.getQuantity() * pos.getEntryPrice()) - pos.getEntryOrder().fee();
        double retPct = (pnl / (pos.getQuantity() * pos.getEntryPrice())) * 100.0;

        trades.add(new Trade(pos.getEntryOrder(), order, pos.getQuantity(), pnl, retPct, pos.getEntryTime(), ts));
        return net;
    }

    private double applySlippage(double price, Order.OrderType type, double rate) {
        return type == Order.OrderType.BUY ? price * (1 + rate) : price * (1 - rate);
    }
}
```

---

## 4. Spring Boot 연동 예시

```java
@Service
public class BacktestService {

    public BacktestResult run(Strategy strategy, List<Bar> bars, BacktestConfig config) {
        BacktestEngine engine = new BacktestEngine(config);
        return engine.run(strategy, bars);
    }
}

@RestController
@RequestMapping("/api")
public class BacktestController {

    @Autowired
    private BacktestService backtestService;

    @PostMapping("/backtest")
    public ResponseEntity<BacktestResult> run(@RequestBody BacktestRequest req) {
        Strategy strategy = StrategyFactory.create(req.strategyType(), req.params());
        BacktestResult result = backtestService.run(strategy, req.bars(), req.config());
        return ResponseEntity.ok(result);
    }
}
```

---

## 5. 실행 흐름 요약

1. **초기화**: cash = initialCapital, position = null
2. **각 봉 순회 (i = 1 ~ n)**:
   - StrategyContext 생성 (bars, i, position, cash, equity)
   - 포지션 있을 때: 손절/익절 → executeSell → Trade 기록
   - 포지션 없을 때: BUY 신호 → Order 생성 → Position 진입
   - equityCurve에 현재 자산 추가
3. **결과**: PerformanceMetrics 계산 후 BacktestResult 반환
