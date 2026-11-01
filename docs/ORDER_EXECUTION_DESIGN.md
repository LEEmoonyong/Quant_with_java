# 주문 체결 시스템 고도화 설계

## 1. 개요

현재 OHLCV 기반 단순 체결 구조를 실전에 가까운 주문·체결 시스템으로 확장한다.

---

## 2. 신규/수정 클래스 구조

```
backtest.engine/
├── order/
│   ├── OrderType.java           # MARKET, LIMIT, STOP, STOP_LIMIT
│   ├── OrderSide.java           # BUY, SELL
│   ├── OrderStatus.java         # NEW, PARTIALLY_FILLED, FILLED, CANCELED, REJECTED
│   ├── OrderRequest.java        # 주문 요청 (타입, 가격, 수량, 옵션)
│   ├── Order.java               # 주문 (상태, 체결 내역 포함, 가변)
│   ├── Fill.java                # 개별 체결 (부분 체결 기록)
│   └── OrderIdGenerator.java
├── execution/
│   ├── ExecutionTiming.java     # NEXT_BAR_OPEN, SAME_BAR_CLOSE
│   ├── ExecutionConfig.java     # 체결 타이밍, 체결 비율 한도 등
│   ├── SlippageModel.java       # interface
│   │   ├── FixedRateSlippage.java
│   │   ├── VolumeBasedSlippage.java
│   │   └── AtrSlippage.java
│   ├── IntrabarSimulator.java   # OHLC 내 가격 경로 시뮬레이션
│   └── OrderExecutor.java       # 주문 체결 로직
├── position/
│   └── Position.java            # 다중 진입/부분 체결 대응
├── trade/
│   └── Trade.java               # Fill 기반 round-trip 집계
├── Bar.java
├── BacktestConfig.java          # ExecutionConfig, SlippageModel 포함
├── BacktestEngine.java          # OrderExecutor 사용
└── ...
```

---

## 3. 클래스별 상세 설계

### 3.1 OrderType, OrderSide, OrderStatus

```java
// OrderType.java
public enum OrderType {
    MARKET,      // 시장가
    LIMIT,       // 지정가
    STOP,        // 스탑 (가격 터치 시 시장가)
    STOP_LIMIT   // 스탑리밋 (가격 터치 시 지정가로 전환)
}

// OrderSide.java
public enum OrderSide { BUY, SELL }

// OrderStatus.java
public enum OrderStatus {
    NEW,              // 주문 접수
    PARTIALLY_FILLED, // 부분 체결
    FILLED,           // 전량 체결
    CANCELED,         // 취소
    REJECTED          // 거부
}
```

---

### 3.2 OrderRequest (주문 요청)

전략이 생성하는 주문 요청. 엔진은 이를 받아 `Order`로 변환한다.

```java
public record OrderRequest(
    OrderType orderType,
    OrderSide side,
    double quantity,
    Double limitPrice,    // LIMIT, STOP_LIMIT용
    Double stopPrice,     // STOP, STOP_LIMIT용
    ExecutionTiming timing
) { ... }
```

---

### 3.3 Order (주문 - 가변)

상태와 체결 내역을 가진 주문. 부분 체결 시 `fills`가 누적된다.

```java
public class Order {
    private final String orderId;
    private final OrderRequest request;
    private OrderStatus status;
    private final List<Fill> fills;      // 체결 내역
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public double getFilledQuantity() { ... }
    public double getRemainingQuantity() { ... }
    public double getAverageFillPrice() { ... }
    public double getTotalFee() { ... }
}
```

---

### 3.4 Fill (체결)

단일 체결 이벤트. 부분 체결 시 하나의 Order에 여러 Fill이 붙는다.

```java
public record Fill(
    String fillId,
    String orderId,
    double quantity,
    double price,
    double fee,
    LocalDateTime timestamp
) {}
```

---

### 3.5 ExecutionTiming (체결 타이밍)

```java
public enum ExecutionTiming {
    NEXT_BAR_OPEN,   // 다음 봉 시가 체결
    SAME_BAR_CLOSE   // 당일(같은 봉) 종가 체결
}
```

---

### 3.6 Intrabar 체결 규칙

OHLCV만 있을 때, 봉 내 가격 경로를 추정해 체결 시점을 시뮬레이션한다.

**가정**: 가격은 open → close로 선형 보간(또는 high/low 경유).

```
Option A: 선형 보간
  open ---(t)--- close

Option B: high/low 경유 (더 실전적)
  open → high → low → close (또는 open → low → high → close)
  휴리스틱: close > open 이면 up-bar, 반대면 down-bar
```

**IntrabarSimulator** 역할:
- Bar, OrderRequest → 체결 가능 구간 계산
- LIMIT: 가격이 limitPrice를 지나면 체결
- STOP: 가격이 stopPrice를 터치하면 시장가 체결
- 거래량 한도: bar.volume * fillLimitPct 이내만 체결

```java
public interface IntrabarSimulator {
    List<Fill> simulateFills(Order order, Bar bar, ExecutionConfig config);
}
```

---

### 3.7 SlippageModel (슬리피지)

```java
public interface SlippageModel {
    /**
     * @param bar      현재/체결 봉
     * @param side     BUY/SELL
     * @param quantity 체결 수량
     * @param basePrice 기준 가격 (시가/종가 등)
     */
    double apply(Bar bar, OrderSide side, double quantity, double basePrice);
}

// FixedRateSlippage: basePrice * (1 ± rate)
// VolumeBasedSlippage: orderQty/bar.volume 비례 슬리피지
// AtrSlippage: ATR * multiplier (변동성 기반)
```

---

### 3.8 ExecutionConfig

```java
public record ExecutionConfig(
    ExecutionTiming defaultTiming,
    double volumeFillLimitPct,   // 봉 거래량의 N%까지만 체결 (0.1 = 10%)
    SlippageModel slippageModel,
    CostModel costModel
) {}
```

---

### 3.9 Position (부분 체결 대응)

부분 체결이 있으면 여러 진입(Fill)을 묶어서 관리한다.

```java
public class Position {
    private final List<PositionLot> lots;  // 진입 단위 (FIFO 등)

    public static class PositionLot {
        double quantity;
        double entryPrice;
        Fill entryFill;
        Double stopLossPrice;
        Double takeProfitPrice;
    }

    public double getTotalQuantity() { ... }
    public double getAverageEntryPrice() { ... }
    // 청산 시 FIFO 또는 지정 로트 선택
}
```

---

### 3.10 Trade (Fill 기반)

진입 Fill들과 청산 Fill들을 매칭해 round-trip 거래를 만든다.
부분 체결이면 하나의 논리적 거래가 여러 Trade로 쪼개질 수 있다.

```java
public record Trade(
    List<Fill> entryFills,
    List<Fill> exitFills,
    double quantity,
    double pnl,
    double returnPct,
    LocalDateTime entryTime,
    LocalDateTime exitTime
) {}
```

---

## 4. BacktestEngine 수정 흐름

```
1. 봉 루프 시작
2. 대기 중인 주문(OrderRequest) 처리
   - ExecutionTiming에 따라 현재 봉 or 다음 봉에서 체결
3. IntrabarSimulator로 봉 내 체결 시뮬레이션
   - 가격이 조건을 만족하면 Fill 생성
   - 거래량 한도 적용
   - SlippageModel 적용
4. Fill → Order 상태 갱신 (PARTIALLY_FILLED / FILLED)
5. Fill → Position 갱신 (진입/청산)
6. Position 청산 완료 시 Trade 생성
7. equityCurve 갱신
```

---

## 5. StrategySignal 확장

전략이 더 다양한 주문 타입을 요청할 수 있도록 확장한다.

```java
public record StrategySignal(
    Signal signal,                    // BUY, SELL, HOLD
    OrderType orderType,              // MARKET, LIMIT, ...
    Double limitPrice,
    Double stopPrice,
    Double quantityOrPct,             // 수량 또는 자본 비율
    ExecutionTiming executionTiming,
    Double stopLossPct,
    Double takeProfitPct,
    Double positionSizePct
) {}
```

---

## 6. 코드 수정 계획 (단계별)

### Phase 1: 기반 클래스 추가 (호환 유지)
- [ ] OrderType, OrderSide, OrderStatus
- [ ] Fill
- [ ] OrderRequest
- [ ] SlippageModel 인터페이스 + FixedRateSlippage (기존 동작 유지)

### Phase 2: Order 리팩토링
- [ ] Order: record → class, status, fills 추가
- [ ] 기존 Order를 "즉시 전량 체결된 Order"로 변환하는 어댑터
- [ ] BacktestResult가 List<Order> 반환 유지

### Phase 3: 체결 타이밍 옵션
- [ ] ExecutionTiming enum
- [ ] ExecutionConfig
- [ ] BacktestEngine: NEXT_BAR_OPEN vs SAME_BAR_CLOSE 분기

### Phase 4: Intrabar + 부분 체결
- [ ] IntrabarSimulator (선형 보간 기본 구현)
- [ ] OrderExecutor (주문→Fill 변환)
- [ ] 거래량 기반 체결 한도

### Phase 5: Position, Trade 확장
- [ ] Position: PositionLot, 부분 체결/FIFO
- [ ] Trade: Fill 리스트 기반

### Phase 6: 슬리피지·주문 타입 확장
- [ ] VolumeBasedSlippage, AtrSlippage
- [ ] LIMIT, STOP, STOP_LIMIT 체결 로직

---

## 7. 기존 API 호환성

- `BacktestResult`: trades, orders, equityCurve, metrics 유지
- `Order`: 기존 record 형태를 `LegacyOrder` 또는 `FilledOrder`로 별도 유지 가능
- Strategy 인터페이스: 기존 `StrategySignal` → `OrderRequest` 변환 레이어 추가

---

## 8. 의존성 다이어그램

```
Strategy.getSignal() → StrategySignal
                           ↓
                    OrderRequest (새)
                           ↓
BacktestEngine ← OrderExecutor ← IntrabarSimulator
                     ↓                ↓
                SlippageModel    Bar (OHLCV)
                     ↓
                Fill → Order (status 갱신)
                     ↓
                Position (lots) → Trade
```
