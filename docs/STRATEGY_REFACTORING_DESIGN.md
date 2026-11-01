# 전략 구조 리팩토링 설계

## 1. 개요

기존 `Strategy` 인터페이스는 `getSignal(StrategyContext)`로 buy/sell 신호를 직접 반환하는 구조였다.
이를 Signal 생성 ↔ Order 생성 분리, 규칙 단위 조합, 파라미터화, 빌더 패턴을 지원하는 구조로 리팩토링한다.

---

## 2. 변경 전 vs 변경 후

### 변경 전 (기존 구조)

```
Strategy.getSignal(ctx) → StrategySignal
                              ↓
BacktestEngine이 직접 Order 생성 (executeLongEntry, executeShortEntry)
```

- Strategy가 진입/청산/리스크를 한 곳에서 처리
- 규칙 재사용·조합 어려움
- 파라미터화가 전략 클래스별로 산재

### 변경 후 (새 구조)

```
StrategyDefinition = EntryRule + ExitRule + Filter(s) + RiskManager + OrderGenerator
                              ↓
SignalGenerator.getSignal(ctx) → StrategySignal
                              ↓
OrderGenerator.toOrderSpec(signal, ctx) → OrderSpec  (선택적)
                              ↓
BacktestEngine이 OrderSpec 또는 StrategySignal으로 Order 생성
```

- Signal 생성과 Order 생성 로직 분리
- EntryRule, ExitRule, Filter, RiskManager 단위로 재사용·조합 가능
- StrategyDefinition 빌더로 전략 조합 및 파라미터화

---

## 3. 신규 컴포넌트

### 3.1 EntryRule

**역할**: 진입 조건 평가

```java
public interface EntryRule {
    Signal evaluate(StrategyContext ctx);  // BUY, SHORT, HOLD
}
```

- 예: `MaCrossoverEntryRule`, `RsiOversoldEntryRule`, `BreakoutEntryRule`

### 3.2 ExitRule

**역할**: 청산 조건 평가 (포지션 보유 중에만 호출)

```java
public interface ExitRule {
    Signal evaluate(StrategyContext ctx);  // SELL, COVER, HOLD
}
```

- 예: `MaCrossoverExitRule`, `RsiOversoldExitRule`, `BreakoutExitRule`

### 3.3 Filter

**역할**: 진입 전 시장 조건 필터링. `allow() == false`면 진입 차단

```java
public interface Filter {
    boolean allow(StrategyContext ctx);
}
```

- 예: `TrendFilter` (가격 > MA일 때만 롱 진입), 변동성 필터, 시간대 필터
- `PassThroughFilter`: 항상 통과

### 3.4 RiskManager

**역할**: 손절/익절/포지션 크기 결정

```java
public interface RiskManager {
    RiskParams compute(StrategyContext ctx, Signal signal);
}

public record RiskParams(Double stopLossPct, Double takeProfitPct, double positionSizePct) { }
```

- 예: `FixedRiskManager` (고정 %), ATR 기반 동적 리스크 등

### 3.5 SignalGenerator

**역할**: EntryRule + ExitRule + Filter를 조합해 `StrategySignal` 생성

```java
public interface SignalGenerator {
    StrategySignal getSignal(StrategyContext ctx);
    default String name() { ... }
}
```

- `CompositeSignalGenerator`: StrategyDefinition 기반 구현

### 3.6 OrderGenerator

**역할**: StrategySignal → OrderSpec 변환 (선택적 확장 포인트)

```java
public interface OrderGenerator {
    OrderSpec toOrderSpec(StrategySignal signal, StrategyContext ctx);
}
```

- 기본: `OrderGenerator.defaultGenerator()` – StrategySignal을 그대로 OrderSpec으로 변환
- 확장: 스케일 인, 브래킷 주문 등

### 3.7 StrategyDefinition

**역할**: 전략 정의를 하나로 묶고, 빌더로 조합 가능하게 함

```java
StrategyDefinition def = StrategyDefinition.builder()
    .name("MaCrossover_TrendFilter")
    .entryRule(new MaCrossoverEntryRule(5, 20))
    .exitRule(new MaCrossoverExitRule(5, 20))
    .filter(new TrendFilter(50))           // 50일선 위에서만 진입
    .riskManager(new FixedRiskManager(0.05, 0.15))
    .orderGenerator(OrderGenerator.defaultGenerator())
    .build();

SignalGenerator gen = def.toSignalGenerator();
Strategy adapter = new StrategyAdapter(gen);  // 기존 Strategy 인터페이스 호환
```

---

## 4. 기존 코드와의 연동

### 4.1 Strategy 어댑터

기존 `BacktestEngine`, `StrategyComparisonService`는 `Strategy` 인터페이스를 사용한다.
새 구조를 그대로 사용하려면 `StrategyAdapter`로 감싼다.

```java
Strategy strategy = new StrategyAdapter(
    MaCrossoverStrategyDefinition.create(5, 20, 0.05, 0.15)
);
BacktestResult result = engine.run(strategy, bars);
```

### 4.2 변경이 필요한 부분

| 대상 | 변경 내용 |
|------|----------|
| `BacktestEngine` | 변경 없음. `Strategy`를 그대로 사용하며, `StrategyAdapter`가 내부에서 `SignalGenerator` 호출 |
| `StrategyFactory` | 새 전략 타입 추가 시 `StrategyDefinition` 기반으로 `StrategyAdapter` 반환 가능 |
| `MaCrossoverStrategy` 등 | 유지. 기존 클래스는 그대로 두고, 새로 만든 `MaCrossoverStrategyDefinition` + `StrategyAdapter`와 병행 사용 |

---

## 5. 파일 구조

```
src/backtest/
├── engine/
│   ├── rule/
│   │   ├── EntryRule.java
│   │   ├── ExitRule.java
│   │   ├── Filter.java
│   │   ├── RiskManager.java
│   │   ├── RiskParams.java
│   │   ├── FixedRiskManager.java
│   │   └── PassThroughFilter.java
│   ├── signal/
│   │   ├── SignalGenerator.java
│   │   └── CompositeSignalGenerator.java
│   ├── order/
│   │   ├── OrderSpec.java
│   │   └── OrderGenerator.java
│   └── strategy/
│       ├── StrategyDefinition.java
│       └── StrategyAdapter.java
└── rule/
    ├── MaCrossoverEntryRule.java
    ├── MaCrossoverExitRule.java
    ├── TrendFilter.java
    └── MaCrossoverStrategyDefinition.java
```

---

## 6. 사용 예시

### 6.1 기본 MA 크로스오버

```java
StrategyDefinition def = MaCrossoverStrategyDefinition.create(5, 20, 0.05, 0.15);
Strategy strategy = new StrategyAdapter(def);
```

### 6.2 추세 필터 + MA 크로스오버

```java
StrategyDefinition def = MaCrossoverStrategyDefinition.create(5, 20, 0.05, 0.15, 50);
Strategy strategy = new StrategyAdapter(def);
```

### 6.3 직접 조합

```java
StrategyDefinition def = StrategyDefinition.builder()
    .name("Custom")
    .entryRule(new MaCrossoverEntryRule(5, 20))
    .exitRule(new MaCrossoverExitRule(5, 20))
    .filter(new TrendFilter(30))
    .filter(someOtherFilter)
    .riskManager(new FixedRiskManager(0.03, 0.10, 0.5))
    .build();
Strategy strategy = new StrategyAdapter(def);
```

---

## 7. 향후 확장

- **전략 DSL**: YAML/JSON 기반 `StrategyDefinition` 파싱
- **파라미터 그리드**: `StrategyDefinition` + 파라미터 맵 → 최적화
- **RsiOversoldEntryRule / ExitRule**: 기존 RsiOversoldStrategy를 규칙으로 분리
- **BreakoutEntryRule / ExitRule**: BreakoutStrategy 규칙 분리
- **ATR 기반 RiskManager**: 변동성에 따른 동적 손절/익절
