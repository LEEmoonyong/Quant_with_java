# 이벤트 기반 백테스트 아키텍처

## 개요

절차형 루프에서 이벤트 기반 구조로의 전환. EventBus + Listener 패턴.

## 이벤트

| 이벤트 | 발생 시점 |
|--------|-----------|
| **OnBarEvent** | 새 봉 처리 시작 |
| **OnSignalEvent** | 전략이 신호 생성 |
| **OnOrderSubmittedEvent** | 주문 제출 |
| **OnOrderFilledEvent** | 주문 체결 |
| **OnPositionOpenedEvent** | 포지션 개설 |
| **OnPositionClosedEvent** | 포지션 청산 |
| **OnPortfolioUpdatedEvent** | 포트폴리오(현금·자산) 갱신 |
| **OnBacktestFinishedEvent** | 백테스트 완료 |

## 컴포넌트 연결

```
                    ┌─────────────────┐
                    │  EventDriven    │
                    │  BacktestEngine │
                    └────────┬────────┘
                             │ publishes OnBarEvent
                             │ calls strategy.getSignal()
                             │ publishes OnSignalEvent
                             │ calls OrderExecutor
                             │ calls portfolio.recordEquity()
                             │ publishes OnBacktestFinishedEvent
                             ▼
┌──────────────┐     ┌─────────────────┐     ┌──────────────────┐
│   Strategy   │     │   EventBus      │     │ OrderExecutor    │
│ getSignal()  │     │ subscribe/      │     │ executeEntry()   │
│              │◄────│ publish         │◄────│ executeExit()    │
└──────────────┘     └────────┬────────┘     └────────┬─────────┘
                              │                       │ publishes
                              │                       │ OnOrderSubmitted
                              │                       │ OnOrderFilled
                              │                       ▼
                              │              ┌──────────────────┐
                              │              │ BacktestPortfolio│
                              └─────────────►│ onOrderFilled()  │
                                             │ publishes        │
                                             │ OnPositionOpened │
                                             │ OnPositionClosed │
                                             │ OnPortfolioUpdated
                                             └──────────────────┘
```

## 사용법

### 기본 실행

```java
EventDrivenBacktestEngine engine = new EventDrivenBacktestEngine(config);
BacktestResult result = engine.run(strategy, bars);
```

### 리스너 등록

```java
EventBus eventBus = new EventBus();
eventBus.subscribe(OnBarEvent.class, e -> System.out.println("Bar: " + e.bar().timestamp()));
eventBus.subscribe(OnSignalEvent.class, e -> System.out.println("Signal: " + e.signal()));
eventBus.subscribe(OnOrderFilledEvent.class, e -> logOrder(e.order()));
eventBus.subscribe(OnPositionOpenedEvent.class, e -> logPosition(e.position()));
eventBus.subscribe(OnBacktestFinishedEvent.class, e -> System.out.println("Done: " + e.result()));

EventDrivenBacktestEngine engine = new EventDrivenBacktestEngine(config, eventBus);
engine.run(strategy, bars);
```

### EventBus API

```java
eventBus.subscribe(OnBarEvent.class, (OnBarEvent e) -> { ... });
eventBus.publish(new OnBarEvent(bar, index, isLast));
```

## 기존 BacktestEngine과의 관계

- **BacktestEngine**: 절차형, 기존 API 유지. 프로덕션 기본 엔진.
- **EventDrivenBacktestEngine**: 이벤트 기반, 리스너/모니터링/로깅 연동에 적합.
- 둘 다 동일한 `BacktestResult` 반환.
