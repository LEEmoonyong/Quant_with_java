# 멀티 종목 포트폴리오 백테스트 엔진 설계

## 1. 개요

단일 포지션 중심 구조를 멀티 종목 포트폴리오 백테스트로 확장한다.

---

## 2. 패키지 구조

```
backtest/
├── engine/
│   ├── Bar.java                 # symbol 필드 추가 (또는 TimeSeriesBar)
│   └── ...
├── portfolio/
│   ├── Portfolio.java           # 현금, 포지션들, 총자산
│   ├── PortfolioPosition.java   # 종목별 포지션
│   ├── PortfolioSnapshot.java   # 시점별 포트폴리오 스냅샷
│   ├── PortfolioEngine.java     # 멀티 종목 백테스트 실행기
│   ├── PortfolioConfig.java     # 제한 조건 (종목/섹터 비중, 동시 보유 수 등)
│   ├── allocation/
│   │   ├── AllocationPolicy.java      # interface
│   │   ├── FixedAmountAllocation.java
│   │   ├── FixedRatioAllocation.java
│   │   └── AtrRiskAllocation.java
│   ├── rebalance/
│   │   ├── RebalanceSchedule.java     # DAILY, WEEKLY, MONTHLY
│   │   └── RebalanceExecutor.java
│   └── guard/
│       └── DrawdownGuard.java         # max portfolio drawdown guard
```

---

## 3. 데이터 모델 확장

### 3.1 Bar (또는 SymbolBar)

종목 식별자 추가.

```java
public record Bar(
    String symbol,        // 종목 코드
    LocalDateTime timestamp,
    double open, double high, double low, double close,
    long volume
) {}
```

### 3.2 MultiAssetTimeSeries

여러 종목의 시계열을 날짜 기준으로 정렬·병합.

```java
public class MultiAssetTimeSeries {
    private final Map<String, List<Bar>> barsBySymbol;
    private final List<LocalDate> tradingDates;  // 전체 거래일

    public List<Bar> getBarsAt(LocalDate date);  // 해당일 전체 종목 봉
    public Bar getBar(String symbol, LocalDate date);
}
```

---

## 4. 핵심 클래스 설계

### 4.1 PortfolioPosition (종목별 포지션)

```java
package backtest.portfolio;

import backtest.engine.Order;
import java.time.LocalDateTime;

/**
 * 종목별 포지션.
 */
public class PortfolioPosition {

    private final String symbol;
    private final String sector;           // 섹터 (비중 제한용)
    private double quantity;
    private double entryPrice;
    private final LocalDateTime entryTime;
    private final Order entryOrder;
    private Double stopLossPrice;
    private Double takeProfitPrice;

    public PortfolioPosition(String symbol, String sector, double quantity, double entryPrice,
                             LocalDateTime entryTime, Order entryOrder,
                             Double stopLossPrice, Double takeProfitPrice) {
        this.symbol = symbol;
        this.sector = sector;
        this.quantity = quantity;
        this.entryPrice = entryPrice;
        this.entryTime = entryTime;
        this.entryOrder = entryOrder;
        this.stopLossPrice = stopLossPrice;
        this.takeProfitPrice = takeProfitPrice;
    }

    public String getSymbol() { return symbol; }
    public String getSector() { return sector; }
    public double getQuantity() { return quantity; }
    public double getEntryPrice() { return entryPrice; }
    public double getMarketValue(double currentPrice) { return quantity * currentPrice; }

    public void addQuantity(double qty, double price) { /* 평균 단가 갱신 */ }
    public void reduceQuantity(double qty) { /* 부분 청산 */ }
}
```

---

### 4.2 Portfolio (포트폴리오 상태)

```java
package backtest.portfolio;

import java.time.LocalDate;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 포트폴리오: 현금, 포지션, 총자산, 가용자금 관리.
 */
public class Portfolio {

    private double cash;
    private final Map<String, PortfolioPosition> positions = new ConcurrentHashMap<>();
    private double peakEquity;  // Drawdown guard용

    public Portfolio(double initialCash) {
        this.cash = initialCash;
        this.peakEquity = initialCash;
    }

    public double getCash() { return cash; }
    public void addCash(double amount) { cash += amount; }
    public void deductCash(double amount) { cash -= amount; }

    public Map<String, PortfolioPosition> getPositions() {
        return Collections.unmodifiableMap(positions);
    }

    public PortfolioPosition getPosition(String symbol) {
        return positions.get(symbol);
    }

    public void addPosition(PortfolioPosition pos) {
        positions.put(pos.getSymbol(), pos);
    }

    public void removePosition(String symbol) {
        positions.remove(symbol);
    }

    /**
     * 총 자산 = 현금 + 모든 포지션 시장가치
     */
    public double getTotalEquity(Map<String, Double> currentPrices) {
        double equity = cash;
        for (PortfolioPosition p : positions.values()) {
            Double price = currentPrices.get(p.getSymbol());
            if (price != null) equity += p.getMarketValue(price);
        }
        return equity;
    }

    /**
     * 가용 자금 (현금 - 이미 예약된 매수 예정 금액 등)
     * 단순 구현: cash만 반환
     */
    public double getAvailableCash() {
        return cash;
    }

    /**
     * 종목별 시장가치 비중
     */
    public double getWeight(String symbol, double price, double totalEquity) {
        PortfolioPosition p = positions.get(symbol);
        if (p == null || totalEquity <= 0) return 0;
        return p.getMarketValue(price) / totalEquity * 100.0;
    }

    /**
     * 섹터별 비중 합계
     */
    public double getSectorWeight(String sector, Map<String, Double> prices, double totalEquity) {
        return positions.values().stream()
                .filter(p -> sector.equals(p.getSector()))
                .mapToDouble(p -> p.getMarketValue(prices.getOrDefault(p.getSymbol(), 0.0)))
                .sum() / totalEquity * 100.0;
    }

    public int getPositionCount() {
        return positions.size();
    }

    public void updatePeakEquity(double equity) {
        if (equity > peakEquity) peakEquity = equity;
    }
    public double getPeakEquity() { return peakEquity; }
}
```

---

### 4.3 PortfolioConfig (제한 조건)

```java
package backtest.portfolio;

import java.util.Map;

/**
 * 포트폴리오 제한 조건.
 */
public record PortfolioConfig(
    double initialCapital,
    int maxPositions,                          // 최대 동시 보유 종목 수
    double maxSymbolWeightPct,                 // 종목별 최대 비중 (%)
    Map<String, Double> maxSectorWeightPct,    // 섹터별 최대 비중 (sector -> %)
    RebalanceSchedule rebalanceSchedule,       // 리밸런싱 주기
    AllocationPolicy allocationPolicy,         // 포지션 사이징
    Double maxPortfolioDrawdownPct,            // 최대 허용 MDD (%) - null = 미사용
    double feeRate,
    double slippageRate
) {
    public double maxSymbolWeightPct() {
        return maxSymbolWeightPct <= 0 ? 100.0 : maxSymbolWeightPct;
    }

    public double getMaxSectorWeight(String sector) {
        return maxSectorWeightPct != null && maxSectorWeightPct.containsKey(sector)
                ? maxSectorWeightPct.get(sector) : 100.0;
    }
}

public enum RebalanceSchedule {
    NONE, DAILY, WEEKLY, MONTHLY
}
```

---

### 4.4 AllocationPolicy (포지션 사이징)

```java
package backtest.portfolio.allocation;

import backtest.engine.Bar;

/**
 * 포지션 사이징 정책.
 */
public interface AllocationPolicy {

    /**
     * @param symbol      종목
     * @param price       현재가
     * @param portfolio   포트폴리오
     * @param context     배분 컨텍스트 (총자산, 가용현금, 리스크 파라미터 등)
     * @return 투자 금액 (원)
     */
    double allocate(String symbol, double price, Portfolio portfolio, AllocationContext context);
}

public record AllocationContext(
    double totalEquity,
    double availableCash,
    int currentPositionCount,
    int maxPositions,
    double atr,           // ATR 기반 시 사이징용
    double riskPerTrade   // ATR 리스크 시 적용할 리스크 금액
) {}

// 고정 금액
public class FixedAmountAllocation implements AllocationPolicy {
    private final double amountPerPosition;
    public FixedAmountAllocation(double amountPerPosition) { this.amountPerPosition = amountPerPosition; }
    @Override
    public double allocate(String symbol, double price, Portfolio portfolio, AllocationContext ctx) {
        return Math.min(amountPerPosition, ctx.availableCash());
    }
}

// 고정 비율 (총자산의 N%)
public class FixedRatioAllocation implements AllocationPolicy {
    private final double pctPerPosition;  // 0.1 = 10%
    @Override
    public double allocate(String symbol, double price, Portfolio portfolio, AllocationContext ctx) {
        double target = ctx.totalEquity() * pctPerPosition;
        return Math.min(target, ctx.availableCash());
    }
}

// ATR 기반 리스크
public class AtrRiskAllocation implements AllocationPolicy {
    private final double riskPct;  // 0.02 = 2% 리스크
    @Override
    public double allocate(String symbol, double price, Portfolio portfolio, AllocationContext ctx) {
        if (ctx.atr() <= 0) return 0;
        double riskAmount = ctx.totalEquity() * riskPct;
        double positionSize = riskAmount / ctx.atr();  // 단순화: ATR 1단위당 리스크
        return Math.min(positionSize * price, ctx.availableCash());
    }
}
```

---

### 4.5 DrawdownGuard (포트폴리오 손실 제한)

```java
package backtest.portfolio.guard;

/**
 * 최대 낙폭 시 거래 중단.
 */
public class DrawdownGuard {

    private final double maxDrawdownPct;
    private boolean triggered = false;

    public DrawdownGuard(double maxDrawdownPct) {
        this.maxDrawdownPct = maxDrawdownPct;
    }

    /**
     * 현재 자산이 peak 대비 maxDrawdownPct 이상 하락했으면 true
     */
    public boolean isTriggered(double currentEquity, double peakEquity) {
        if (triggered) return true;
        if (peakEquity <= 0) return false;
        double drawdownPct = (peakEquity - currentEquity) / peakEquity * 100.0;
        if (drawdownPct >= maxDrawdownPct) {
            triggered = true;
            return true;
        }
        return false;
    }

    public void reset() { triggered = false; }
}
```

---

### 4.6 PortfolioEngine (메인 실행기)

```java
package backtest.portfolio;

import backtest.engine.*;
import java.time.LocalDate;
import java.util.*;

/**
 * 멀티 종목 포트폴리오 백테스트 엔진.
 */
public class PortfolioEngine {

    private final PortfolioConfig config;
    private final MultiAssetTimeSeries data;

    public PortfolioEngine(PortfolioConfig config, MultiAssetTimeSeries data) {
        this.config = config;
        this.data = data;
    }

    public PortfolioResult run(PortfolioStrategy strategy) {
        Portfolio portfolio = new Portfolio(config.initialCapital());
        DrawdownGuard guard = config.maxPortfolioDrawdownPct() != null
                ? new DrawdownGuard(config.maxPortfolioDrawdownPct()) : null;

        List<Trade> allTrades = new ArrayList<>();
        List<Double> equityCurve = new ArrayList<>();
        Map<LocalDate, RebalanceAction> rebalances = new HashMap<>();

        LocalDate lastRebalance = null;

        for (LocalDate date : data.getTradingDates()) {
            Map<String, Double> prices = getPricesAt(data, date);
            double equity = portfolio.getTotalEquity(prices);
            portfolio.updatePeakEquity(equity);

            // Drawdown guard
            if (guard != null && guard.isTriggered(equity, portfolio.getPeakEquity())) {
                equityCurve.add(equity);
                continue;  // 신규 매수/리밸런싱 중단
            }

            // 리밸런싱 주기 체크
            boolean shouldRebalance = shouldRebalance(date, lastRebalance);

            if (shouldRebalance) {
                List<Order> rebalanceOrders = strategy.generateRebalanceOrders(
                        portfolio, prices, date, config);
                executeOrders(portfolio, rebalanceOrders, prices, date, allTrades);
                lastRebalance = date;
                rebalances.put(date, RebalanceAction.executed());
            }

            // 일별 전략 신호 처리 (리밸런싱 외 매매)
            List<Order> signalOrders = strategy.generateOrders(portfolio, data, date);
            executeOrders(portfolio, signalOrders, prices, date, allTrades);

            equityCurve.add(portfolio.getTotalEquity(prices));
        }

        PerformanceMetrics metrics = PerformanceMetrics.from(
                allTrades, equityCurve, config.initialCapital());
        return new PortfolioResult(allTrades, equityCurve, metrics, config);
    }

    private boolean shouldRebalance(LocalDate date, LocalDate lastRebalance) {
        return switch (config.rebalanceSchedule()) {
            case NONE -> false;
            case DAILY -> true;
            case WEEKLY -> lastRebalance == null || date.getDayOfWeek() == DayOfWeek.MONDAY;
            case MONTHLY -> lastRebalance == null || date.getDayOfMonth() == 1;
        };
    }

    private void executeOrders(Portfolio portfolio, List<Order> orders,
                               Map<String, Double> prices, LocalDate date, List<Trade> trades) {
        for (Order order : orders) {
            if (!checkConstraints(portfolio, order, prices)) continue;
            executeOrder(portfolio, order, prices, date, trades);
        }
    }

    private boolean checkConstraints(Portfolio portfolio, Order order, Map<String, Double> prices) {
        double equity = portfolio.getTotalEquity(prices);
        if (order.type() == Order.OrderType.BUY) {
            if (portfolio.getPositionCount() >= config.maxPositions()
                    && portfolio.getPosition(order.symbol()) == null) return false;
            double newWeight = (order.quantity() * order.executedPrice()) / equity * 100;
            if (newWeight > config.maxSymbolWeightPct()) return false;
            String sector = getSector(order.symbol());
            double sectorWeight = portfolio.getSectorWeight(sector, prices, equity);
            if (sectorWeight >= config.getMaxSectorWeight(sector)) return false;
        }
        return true;
    }
}
```

---

### 4.7 PortfolioStrategy (전략 인터페이스)

```java
package backtest.portfolio;

import backtest.engine.Order;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 멀티 종목 전략.
 */
public interface PortfolioStrategy {

    /**
     * 해당일 매매 주문 생성 (리밸런싱 제외)
     */
    List<Order> generateOrders(Portfolio portfolio, MultiAssetTimeSeries data, LocalDate date);

    /**
     * 리밸런싱 주문 생성
     */
    List<Order> generateRebalanceOrders(Portfolio portfolio, Map<String, Double> prices,
                                        LocalDate date, PortfolioConfig config);
}
```

---

## 5. 체크 제한 로직 요약

| 제한 | 체크 시점 | 로직 |
|------|-----------|------|
| 종목별 최대 비중 | 매수/리밸런싱 시 | `positionValue / totalEquity <= maxSymbolWeightPct` |
| 섹터별 최대 비중 | 매수/리밸런싱 시 | `sectorValue / totalEquity <= maxSectorWeight(sector)` |
| 최대 동시 보유 수 | 매수 시 | `positionCount < maxPositions` (신규 진입만) |
| 리밸런싱 | 거래일 루프 | `rebalanceSchedule`에 따라 주기 체크 |
| Drawdown guard | 매 거래일 | `(peak - current) / peak >= maxDrawdownPct` → 신규 매수 중단 |

---

## 6. 리팩토링 단계

### Phase 1: 기본 구조
- [ ] `Bar`에 symbol 추가 (또는 `SymbolBar`)
- [ ] `Portfolio`, `PortfolioPosition` 도입
- [ ] `MultiAssetTimeSeries` 구현

### Phase 2: PortfolioEngine
- [ ] `PortfolioEngine`, `PortfolioConfig`
- [ ] 단일 종목 전략을 멀티 시그널로 확장

### Phase 3: 제한 조건
- [ ] 종목/섹터 비중, 최대 포지션 수
- [ ] `AllocationPolicy` (FixedAmount, FixedRatio, AtrRisk)

### Phase 4: 리밸런싱
- [ ] `RebalanceSchedule`, `RebalanceExecutor`
- [ ] `PortfolioStrategy.generateRebalanceOrders`

### Phase 5: DrawdownGuard
- [ ] `DrawdownGuard` 통합
- [ ] guard 발동 시 동작 (청산/중단) 정책

---

## 7. 기존 코드와의 관계

| 기존 | 변경 |
|------|------|
| `BacktestEngine` | 단일 종목용 유지, `PortfolioEngine`은 별도 |
| `Position` | `PortfolioPosition`과 병행 또는 `PortfolioPosition`이 내부적으로 활용 |
| `Strategy` | `PortfolioStrategy`는 종목별 신호 + 리밸런싱 주문 반환 |
| `Bar` | symbol 필드 추가 또는 `SymbolBar` 상속 |

---

## 8. 예시 PortfolioStrategy

```java
public class EqualWeightRebalanceStrategy implements PortfolioStrategy {

    @Override
    public List<Order> generateOrders(Portfolio portfolio, MultiAssetTimeSeries data, LocalDate date) {
        return List.of();  // 리밸런싱만 사용
    }

    @Override
    public List<Order> generateRebalanceOrders(Portfolio portfolio, Map<String, Double> prices,
                                               LocalDate date, PortfolioConfig config) {
        List<String> universe = config.targetUniverse();  // 대상 종목
        double equity = portfolio.getTotalEquity(prices);
        double targetPerSymbol = equity / universe.size() * (1 - 0.02);  // 2% 현금 유지

        List<Order> orders = new ArrayList<>();
        for (String symbol : universe) {
            double price = prices.getOrDefault(symbol, 0.0);
            if (price <= 0) continue;
            PortfolioPosition pos = portfolio.getPosition(symbol);
            double currentValue = pos != null ? pos.getMarketValue(price) : 0;
            double targetValue = Math.min(targetPerSymbol, config.maxSymbolWeightPct() / 100 * equity);
            double diff = targetValue - currentValue;

            if (Math.abs(diff) / price < 1) continue;  // 최소 1주 이상
            if (diff > 0) {
                orders.add(Order.buy(symbol, diff / price, price, date));
            } else {
                orders.add(Order.sell(symbol, -diff / price, price, date));
            }
        }
        return orders;
    }
}
```
