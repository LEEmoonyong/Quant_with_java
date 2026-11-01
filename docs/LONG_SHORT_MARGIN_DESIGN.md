# 롱/숏 공매도·레버리지·증거금 설계

## 1. 핵심 개념 정리

### 1.1 포지션 방향

| 방향 | 진입 | 청산 | 미실현 손익 |
|------|------|------|-------------|
| **롱** | 매수(BUY) | 매도(SELL) | (현재가 - 진입가) × 수량 |
| **숏** | 매도(SELL, 공매도) | 매수(BUY, 커버) | (진입가 - 현재가) × 수량 |

### 1.2 손익 공식

**롱 포지션:**
```
실현 PnL = (청산가 - 진입가) × 수량 - 진입수수료 - 청산수수료
미실현 PnL = (현재가 - 진입가) × 수량
```

**숏 포지션:**
```
실현 PnL = (진입가 - 청산가) × 수량 - 진입수수료 - 청산수수료 - 차입비용
미실현 PnL = (진입가 - 현재가) × 수량
```

가격이 하락하면 숏은 수익, 상승하면 손실이다.

---

## 2. 수수료 계산

**진입(BUY or SELL to open):**
```
수수료 = 체결금액 × feeRate = (수량 × 체결가) × feeRate
```

**청산(SELL or BUY to close):**
```
수수료 = 체결금액 × feeRate = (수량 × 체결가) × feeRate
```

롱/숏 구분 없이 모두 체결금액 기준 동일 적용.

---

## 3. 증거금·레버리지·유지증거금

### 3.1 초기증거금 (Initial Margin)

```
초기증거금 = 포지션 공시가치 / 레버리지
포지션 공시가치 = |수량 × 현재가|
```

예: 100만원 규모, 레버리지 2배 → 초기증거금 50만원

### 3.2 유지증거금 (Maintenance Margin)

```
유지증거금 = 초기증거금 × 유지증거금률
```

예: 유지증거금률 80% → 초기 50만원이면 유지 40만원

### 3.3 자산(Equity)

```
Equity = 현금 + Σ(롱 미실현 PnL) + Σ(숏 미실현 PnL) - Σ(차입비용 누적)
       = 현금 + Σ(롱 position market value - 롱 cost basis)
              + Σ(숏 sale proceeds - 숏 current cover cost) - borrowFeeAccrued
```

롱: `marketValue = quantity × currentPrice`, `costBasis = quantity × entryPrice`  
→ 기여분 = `marketValue - costBasis` = 미실현 PnL

숏: `saleProceeds = quantity × entryPrice`, `coverCost = quantity × currentPrice`  
→ 기여분 = `saleProceeds - coverCost` = 미실현 PnL

### 3.4 마진 레벨 (Margin Level)

```
마진 레벨 = Equity / Σ(사용증거금)
사용증거금 = Σ(포지션 공시가치 / 레버리지)
```

### 3.5 마진 콜 (Margin Call)

```
마진 콜 조건: Equity < Σ(유지증거금)
```

또는

```
마진 레벨 < 유지증거금률 역수 (예: 1/0.8 = 1.25)
```

### 3.6 청산 (Liquidation)

```
청산 조건: Equity <= 청산선 (예: 사용증거금의 50%)
```

또는

```
마진 레벨 <= 청산 마진 레벨 (예: 1.0)
```

---

## 4. 차입 비용 (Borrow Fee)

```
일일 차입비용 = 숏 공시가치 × 연차입费率 / 365
```

예: 100만원 숏, 연 5% → 일 100만 × 0.05 / 365 ≈ 137원

---

## 5. 클래스 설계 및 Java 코드 뼈대

### 5.1 PositionSide (포지션 방향)

```java
package backtest.engine;

public enum PositionSide {
    LONG,   // 양수 수량, 매수 보유
    SHORT   // 음수 수량 개념 (또는 quantity > 0 + side)
}
```

### 5.2 Position (롱/숏 통합)

```java
package backtest.engine;

import java.time.LocalDateTime;

/**
 * 롱/숏 포지션 통합.
 * quantity는 항상 양수, side로 롱/숏 구분.
 */
public class Position {

    private final PositionSide side;
    private final double quantity;
    private final double entryPrice;
    private final LocalDateTime entryTime;
    private final Order entryOrder;
    private final Double stopLossPrice;
    private final Double takeProfitPrice;
    private double borrowFeeAccrued;  // 누적 차입비용 (숏만)

    public Position(PositionSide side, double quantity, double entryPrice,
                    LocalDateTime entryTime, Order entryOrder,
                    Double stopLossPrice, Double takeProfitPrice) {
        if (quantity <= 0) throw new IllegalArgumentException("수량은 0보다 커야 합니다.");
        this.side = side;
        this.quantity = quantity;
        this.entryPrice = entryPrice;
        this.entryTime = entryTime;
        this.entryOrder = entryOrder;
        this.stopLossPrice = stopLossPrice;
        this.takeProfitPrice = takeProfitPrice;
        this.borrowFeeAccrued = 0;
    }

    public PositionSide getSide() { return side; }
    public double getQuantity() { return quantity; }
    public double getEntryPrice() { return entryPrice; }
    public double getBorrowFeeAccrued() { return borrowFeeAccrued; }
    public void addBorrowFee(double fee) { borrowFeeAccrued += fee; }

    public boolean isLong() { return side == PositionSide.LONG; }
    public boolean isShort() { return side == PositionSide.SHORT; }

    /**
     * 포지션 공시가치 (항상 양수)
     */
    public double getNotionalValue(double currentPrice) {
        return quantity * currentPrice;
    }

    /**
     * 미실현 손익 (차입비용 제외)
     * 롱: (현재가 - 진입가) × 수량
     * 숏: (진입가 - 현재가) × 수량
     */
    public double getUnrealizedPnL(double currentPrice) {
        return isLong()
                ? (currentPrice - entryPrice) * quantity
                : (entryPrice - currentPrice) * quantity;
    }

    /**
     * 미실현 손익 - 차입비용 반영
     */
    public double getUnrealizedPnLNetOfBorrowFee(double currentPrice) {
        return getUnrealizedPnL(currentPrice) - borrowFeeAccrued;
    }

    /**
     * 손절/익절 체크
     * 롱: 손절 = low <= sl, 익절 = high >= tp
     * 숏: 손절 = high >= sl (가격 상승), 익절 = low <= tp (가격 하락)
     */
    public boolean isStopLossHit(double barLow, double barHigh) {
        if (stopLossPrice == null) return false;
        return isLong() ? barLow <= stopLossPrice : barHigh >= stopLossPrice;
    }

    public boolean isTakeProfitHit(double barLow, double barHigh) {
        if (takeProfitPrice == null) return false;
        return isLong() ? barHigh >= takeProfitPrice : barLow <= takeProfitPrice;
    }
}
```

### 5.3 Order (롱/숏 구분)

```java
// OrderType을 BUY/SELL 유지하되, Position과 조합하여 해석:
// 롱 진입: BUY, 롱 청산: SELL
// 숏 진입: SELL, 숏 청산: BUY

// symbol 추가 시 멀티종목 대비
public record Order(
    OrderType type,      // BUY, SELL
    double quantity,
    double price,
    double executedPrice,
    double fee,
    LocalDateTime timestamp,
    boolean isShort     // true = 숏 진입/청산
) {
    public double getAmount() { return quantity * executedPrice; }
}
```

### 5.4 Trade (롱/숏 통합)

```java
package backtest.engine;

import java.time.LocalDateTime;

public record Trade(
    Order entryOrder,
    Order exitOrder,
    PositionSide side,
    double quantity,
    double pnl,              // 수수료·차입비용 반영 실현손익
    double returnPct,
    double borrowFee,        // 해당 거래의 차입비용 (숏만 > 0)
    LocalDateTime entryTime,
    LocalDateTime exitTime
) {
    public boolean isWinner() { return pnl > 0; }
    public boolean isLong() { return side == PositionSide.LONG; }
    public boolean isShort() { return side == PositionSide.SHORT; }
}
```

**Trade PnL 계산:**
```java
// 롱
double pnlLong = (exitPrice - entryPrice) * quantity - entryFee - exitFee;

// 숏
double pnlShort = (entryPrice - exitPrice) * quantity - entryFee - exitFee - borrowFee;
```

### 5.5 MarginAccount (증거금 관리)

```java
package backtest.engine.margin;

import java.util.List;

/**
 * 현금, 포지션, 레버리지를 반영한 증거금/자산 관리.
 */
public class MarginAccount {

    private double cash;
    private final double leverage;
    private final double maintenanceMarginRate;  // 0.8 = 80%
    private final double liquidationMarginLevel; // 1.0 = 100% (마진레벨 이하면 청산)

    public MarginAccount(double initialCash, double leverage,
                         double maintenanceMarginRate, double liquidationMarginLevel) {
        this.cash = initialCash;
        this.leverage = leverage;
        this.maintenanceMarginRate = maintenanceMarginRate;
        this.liquidationMarginLevel = liquidationMarginLevel;
    }

    public double getCash() { return cash; }
    public void addCash(double amount) { cash += amount; }
    public void deductCash(double amount) { cash -= amount; }

    /**
     * 사용증거금 = Σ(포지션 공시가치 / 레버리지)
     */
    public double getUsedMargin(List<Position> positions, double currentPrice) {
        return positions.stream()
                .mapToDouble(p -> p.getNotionalValue(currentPrice) / leverage)
                .sum();
    }

    /**
     * 유지증거금 = 사용증거금 × 유지증거금률
     */
    public double getMaintenanceMargin(List<Position> positions, double currentPrice) {
        return getUsedMargin(positions, currentPrice) * maintenanceMarginRate;
    }

    /**
     * 자산 = 현금 + Σ(미실현 PnL) - Σ(차입비용)
     */
    public double getEquity(List<Position> positions, double currentPrice) {
        double equity = cash;
        for (Position p : positions) {
            equity += p.getUnrealizedPnLNetOfBorrowFee(currentPrice);
        }
        return equity;
    }

    /**
     * 마진 레벨 = Equity / UsedMargin
     */
    public double getMarginLevel(List<Position> positions, double currentPrice) {
        double used = getUsedMargin(positions, currentPrice);
        if (used <= 0) return Double.POSITIVE_INFINITY;
        return getEquity(positions, currentPrice) / used;
    }

    /**
     * 마진 콜 여부
     */
    public boolean isMarginCall(List<Position> positions, double currentPrice) {
        double equity = getEquity(positions, currentPrice);
        double maintenance = getMaintenanceMargin(positions, currentPrice);
        return equity < maintenance;
    }

    /**
     * 청산 여부
     */
    public boolean isLiquidated(List<Position> positions, double currentPrice) {
        double level = getMarginLevel(positions, currentPrice);
        return level <= liquidationMarginLevel;
    }
}
```

### 5.6 BacktestConfig 확장 (마진 관련)

```java
public record BacktestConfig(
    double initialCapital,
    double feeRate,
    double slippageRate,
    double leverage,                 // 1.0 = 무레버, 2.0 = 2배
    double maintenanceMarginRate,    // 0.8
    double liquidationMarginLevel,   // 1.0
    double borrowFeeRateAnnual      // 0.05 = 연 5%
) {
    public static BacktestConfig defaults() {
        return new BacktestConfig(10_000_000, 0.001, 0.0005, 1.0, 0.8, 1.0, 0.05);
    }
}
```

### 5.7 PerformanceMetrics 확장 (롱/숏 구분)

```java
public record PerformanceMetrics(
    double totalReturnPct,
    double maxDrawdownPct,
    double winRatePct,
    int totalTrades,
    int winningTrades,
    int losingTrades,
    double totalFees,
    double totalBorrowFee,    // 차입비용 합계
    double profitFactor,
    double sharpeRatio,
    // 롱/숏 분리
    int longTrades,
    int shortTrades,
    double longPnl,
    double shortPnl
) {
    public static PerformanceMetrics from(List<Trade> trades, List<Double> equityCurve, double initialCapital) {
        // ...
        double totalBorrowFee = trades.stream().mapToDouble(Trade::borrowFee).sum();
        int longTrades = (int) trades.stream().filter(Trade::isLong).count();
        int shortTrades = trades.size() - longTrades;
        double longPnl = trades.stream().filter(Trade::isLong).mapToDouble(Trade::pnl).sum();
        double shortPnl = trades.stream().filter(Trade::isShort).mapToDouble(Trade::pnl).sum();
        // ...
    }
}
```

---

## 6. BacktestEngine 변경 흐름 (개념)

```
매 봉:
  1. 차입비용 적립 (숏 포지션)
     borrowFee += shortNotional * borrowFeeRate / 365
  2. 포지션별 손절/익절 체크 (롱/숏 각각 방향 반대)
  3. 마진 체크
     if (isLiquidated) → 강제 청산 전체
     else if (isMarginCall) → (선택) 경고 또는 일부 청산
  4. 전략 신호에 따른 신규 진입
     - 가용 증거금 = Equity - UsedMargin
     - 레버리지 고려해 최대 진입 규모 산출
  5. Equity 갱신, equityCurve에 추가
```

---

## 7. 수식 요약

| 항목 | 롱 | 숏 |
|------|-----|-----|
| 미실현 PnL | (현재가 - 진입가) × 수량 | (진입가 - 현재가) × 수량 |
| 실현 PnL | (청산가 - 진입가) × 수량 - 수수료 | (진입가 - 청산가) × 수량 - 수수료 - 차입비용 |
| 수수료 | 체결금액 × feeRate | 동일 |
| 차입비용 | 0 | 숏 공시가치 × 연차입费率 / 365 (일별) |
| 손절 방향 | 가격 하락 (low ≤ sl) | 가격 상승 (high ≥ sl) |
| 익절 방향 | 가격 상승 (high ≥ tp) | 가격 하락 (low ≤ tp) |
| 청산 시 현금 | 매도 대금 - 수수료 | (매도대금 - 매수대금) - 수수료 - 차입비용 |

---

## 8. 리팩토링 단계

1. `PositionSide` enum 추가
2. `Position`에 `side`, `borrowFeeAccrued` 추가, PnL/손절·익절 로직 분기
3. `Order`에 `isShort` (또는 `PositionSide`) 추가
4. `Trade`에 `side`, `borrowFee` 추가
5. `MarginAccount` 신규
6. `BacktestConfig`에 레버리지·증거금·차입비 파라미터 추가
7. `BacktestEngine`에 마진 체크·차입비·강제청산 로직 추가
8. `PerformanceMetrics`에 `totalBorrowFee`, `longPnl`, `shortPnl` 추가
