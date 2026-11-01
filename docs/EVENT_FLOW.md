# EventDrivenBacktestEngine 이벤트 흐름

## 이벤트 타입

| 이벤트 | 발행 시점 |
|--------|-----------|
| `OnBarEvent` | 매 Bar 처리 시작 |
| `OnSignalEvent` | 전략 신호 생성 |
| `OnDecisionEvent` | 진입/청산 결정 (ENTRY_LONG, EXIT_SIGNAL 등) |
| `OnOrderSubmittedEvent` | 주문 제출 |
| `OnOrderFilledEvent` | 주문 체결 |
| `OnOrderRejectedEvent` | 주문 거절 |
| `OnPositionSizeCalculatedEvent` | 포지션 사이징 |
| `OnPositionOpenedEvent` | 포지션 오픈 |
| `OnPositionClosedEvent` | 포지션 청산 |
| `OnAssetChangeEvent` | 자산 변경 |
| `OnPortfolioUpdatedEvent` | 포트폴리오 갱신 |
| `OnBacktestFinishedEvent` | 백테스트 종료 |

## 실행 순서

```
for each bar (i = 0..n-1):
  1. OnBarEvent(i, bar)
  2. (next-bar-open 모드) pendingEntry/pendingExit 처리
     → OnDecisionEvent
     → OrderExecutor 실행 → OnOrderSubmittedEvent → (체결) OnOrderFilledEvent
  3. 포지션 있으면:
     - SL/TP 체크 → OnDecisionEvent(EXIT_*) → OrderExecutor
     - 신호 기반 청산 → OnSignalEvent, OnDecisionEvent → OrderExecutor
  4. 포지션 없으면:
     - getSignal() → OnSignalEvent
     - 진입 시 OnDecisionEvent(ENTRY_LONG) → OrderExecutor.executeEntry
       → OnOrderSubmittedEvent → OnOrderFilledEvent → OnPositionOpenedEvent
  5. OnPortfolioUpdatedEvent (변경 시)

OnBacktestFinishedEvent
```

## 주문/체결 Lifecycle

1. **OrderSubmitted**: 주문 생성, 주문서 제출
2. **OrderFilled**: 체결 완료 (현재 partial fill 미지원)
3. **OrderRejected**: 체결 불가 (잔고 부족 등)

## 포지션 Lifecycle

1. **PositionOpened**: 진입 체결 시
2. **PositionClosed**: 청산 체결 시 (SL/TP/신호)
