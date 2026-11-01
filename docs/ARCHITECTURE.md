# 백테스트 엔진 아키텍처

## 1. 클래스 관계도

```
                    ┌─────────────────┐
                    │      Bar        │
                    │ (OHLCV 데이터)  │
                    └────────┬────────┘
                             │
                             │ uses
                             ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                         Strategy (interface)                             │
│  getSignal(bars, currentIndex, currentPosition) → Signal                 │
└─────────────────────────────────────────────────────────────────────────┘
                             │
                             │ returns
                             ▼
                    ┌─────────────────┐
                    │     Signal      │
                    │ BUY|SELL|HOLD   │
                    └────────┬────────┘
                             │
         ┌───────────────────┼───────────────────┐
         │                   │                   │
         ▼                   ▼                   ▼
┌─────────────────┐  ┌─────────────────┐  ┌─────────────────┐
│     Order       │  │    Position     │  │      Trade      │
│ (실행된 주문)   │  │  (보유 포지션)  │  │ (완료된 거래)   │
└────────┬────────┘  └────────┬────────┘  └────────┬────────┘
         │                    │                    │
         │  entryOrder        │                    │ entryOrder
         └────────────────────┼────────────────────┤ exitOrder
                              │                    │
                              └────────────────────┘
                                         │
                                         │ aggregates
                                         ▼
                              ┌─────────────────────┐
                              │ PerformanceMetrics  │
                              │ (성과 지표)         │
                              └─────────────────────┘
                                         ▲
                                         │ computes
┌────────────────────────────────────────┴────────────────────────────────┐
│                         BacktestEngine                                  │
│  run(strategy, bars) → BacktestResult                                   │
│  - 수수료/슬리피지 적용                                                  │
│  - Order/Position/Trade 생성 및 관리                                     │
└─────────────────────────────────────────────────────────────────────────┘
         │
         │ produces
         ▼
┌─────────────────┐     ┌─────────────────┐
│ BacktestResult  │────▶│ BacktestConfig  │
│ (trades, equity,│     │ (초기자본, 수수료)│
│  metrics)       │     └─────────────────┘
└─────────────────┘
```

---

## 2. 클래스별 역할

| 클래스 | 역할 |
|--------|------|
| **Bar** | OHLCV 시계열의 단일 봉 (timestamp, open, high, low, close, volume) |
| **Signal** | 전략이 반환하는 매매 신호 (BUY, SELL, HOLD) |
| **Strategy** | `getSignal()` 구현 - 과거 데이터와 포지션을 보고 신호 반환 |
| **Order** | 체결된 주문 (가격, 수량, 수수료, 슬리피지 반영 가격) |
| **Position** | 현재 보유 포지션 (진입가, 수량, 미실현 손익 계산) |
| **Trade** | 완료된 round-trip 거래 (진입→청산, PnL, 수익률) |
| **PerformanceMetrics** | 총 수익률, MDD, 승률, 거래 횟수, Profit Factor 등 |
| **BacktestEngine** | 시뮬레이션 실행, Order/Position/Trade 생성, 지표 계산 |
| **BacktestConfig** | 초기 자본, 수수료율, 슬리피지율 |
| **BacktestResult** | 거래 내역, 자산 곡선, 성과 지표 묶음 |

---

## 3. 실행 흐름도

```
[시작]
   │
   ▼
┌──────────────────────────────────────┐
│  BacktestEngine.run(strategy, bars)  │
│  BacktestConfig 로드                  │
└──────────────────┬───────────────────┘
                   │
                   ▼
┌──────────────────────────────────────┐
│  초기화: cash = initialCapital       │
│          position = null             │
│          equityCurve = [cash]        │
└──────────────────┬───────────────────┘
                   │
                   ▼
         ┌─────────────────────┐
         │ bars 순회 (i=1 ~ n) │
         └──────────┬──────────┘
                    │
                    ▼
         ┌─────────────────────────────────────┐
         │  strategy.getSignal(bars, i, pos)   │
         └──────────┬──────────────────────────┘
                    │
        ┌───────────┼───────────┐
        │           │           │
        ▼           ▼           ▼
    [HOLD]      [BUY]       [SELL]
        │           │           │
        │           │     position != null?
        │           │           │
        │           │     ┌─────┴─────┐
        │           │     ▼           ▼
        │           │   Yes          No
        │           │     │           │
        │           ▼     │           │
        │    position==null?         │
        │     ┌─────┴─────┐          │
        │     ▼           ▼          │
        │   Yes          No          │
        │     │           │          │
        │     ▼           │          │
        │  주문가능금액확인  │          │
        │     │           │          │
        │     ▼           │          │
        │  Order 생성     │          │
        │  (슬리피지적용)  │          │
        │     │           │          │
        │     ▼           │          │
        │  Position 생성  │          │
        │  cash -= cost   │          │
        │     │           │          │
        │     │           ▼          │
        │     │     Order 생성       │
        │     │     Trade 생성       │
        │     │     cash += proceeds │
        │     │     position = null  │
        │     │           │          │
        └─────┴───────────┴──────────┘
                    │
                    ▼
         ┌─────────────────────┐
         │  equityCurve.append │
         │  (cash + position)  │
         └──────────┬──────────┘
                    │
                    ▼
              다음 봉으로
                    │
                    ▼
         ┌─────────────────────┐
         │  루프 종료?         │
         └──────────┬──────────┘
                    │
          No ◀──────┴──────▶ Yes
                    │
                    ▼
┌──────────────────────────────────────┐
│  PerformanceMetrics.from(            │
│    trades, equityCurve, initialCap)  │
│  - totalReturnPct                    │
│  - maxDrawdownPct                    │
│  - winRatePct                        │
└──────────────────┬───────────────────┘
                   │
                   ▼
┌──────────────────────────────────────┐
│  return BacktestResult               │
│  (trades, orders, equity, metrics)   │
└──────────────────┬───────────────────┘
                   │
                   ▼
                 [종료]
```

---

## 4. 수수료/슬리피지 적용 방식

| 항목 | 적용 시점 | 계산 |
|------|-----------|------|
| **슬리피지** | Order 생성 시 | 매수: `executedPrice = price × (1 + slippageRate)` |
| | | 매도: `executedPrice = price × (1 - slippageRate)` |
| **수수료** | 체결 시 | `fee = quantity × executedPrice × feeRate` |
| | | 매수 시: `cash -= amount + fee` |
| | | 매도 시: `cash += amount - fee` |

---

## 5. Spring Boot 연동 예시

```java
@Service
public class BacktestService {
    private final BacktestEngine engine = new BacktestEngine(BacktestConfig.defaults());

    public BacktestResult runBacktest(Strategy strategy, List<Bar> bars) {
        return engine.run(strategy, bars);
    }
}

@RestController
@RequestMapping("/api/backtest")
public class BacktestController {
    @Autowired
    private BacktestService backtestService;

    @PostMapping
    public BacktestResult run(@RequestBody BacktestRequest request) {
        Strategy strategy = resolveStrategy(request.getStrategyType(), request.getParams());
        return backtestService.runBacktest(strategy, request.getBars());
    }
}
```

---

## 6. 패키지 구조

```
backtest/
├── engine/
│   ├── Bar.java
│   ├── Signal.java
│   ├── Strategy.java
│   ├── Order.java
│   ├── Position.java
│   ├── Trade.java
│   ├── PerformanceMetrics.java
│   ├── BacktestConfig.java
│   ├── BacktestResult.java
│   └── BacktestEngine.java
└── strategy/
    ├── SmaCrossoverStrategy.java
    └── (다른 전략 구현체...)
```
