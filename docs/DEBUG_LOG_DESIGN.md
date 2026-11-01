# 디버그 로그 시스템 설계

## 개요

백테스트 엔진의 단계별 디버깅·분석용 로그 수집 및 CSV/JSON 내보내기.

## 수집 항목

| 항목 | 클래스 | 설명 |
|------|--------|------|
| 1. 바별 전략 신호 | SignalLog | signal, stopLossPct, takeProfitPct, positionSizePct, isShort |
| 2. 진입/청산 이유 | DecisionTrace | ENTRY_LONG/SHORT, EXIT_SIGNAL, EXIT_STOP_LOSS, EXIT_TAKE_PROFIT, EXIT_LIQUIDATION, EXIT_FORCE_DELIST |
| 3. SL/TP 발동 이유 | DecisionTrace | details에 bar low/high, sl/tp 가격 |
| 4. 포지션 크기 근거 | PositionSizeCalcLog | availableCash, volumeLimitPct, requestedPct, qtyByCash, qtyByVolume, finalQty, constraintApplied |
| 5. 주문 거절 사유 | OrderRejectionLog | INSUFFICIENT_CASH, ZERO_QUANTITY, INVALID_PROCEEDS |
| 6. 자산 변화 이유 | AssetChangeLog | ENTRY_COST, EXIT_PROCEEDS, cashBefore/After, equityBefore/After, delta |
| 7. 실행 추적 | ExecutionTrace | ORDER_SUBMITTED, ORDER_FILLED, ORDER_REJECTED |
| 8. 거래별 통합 | TradeLog | entry/exit decision, execution traces, asset changes |

## 클래스 구조

```
backtest.engine.log/
├── SignalLog              # 바별 신호
├── DecisionTrace          # 진입/청산/SL/TP 결정
├── ExecutionTrace         # 주문 실행 추적
├── PositionSizeCalcLog    # 포지션 크기 계산
├── OrderRejectionLog      # 주문 거절
├── AssetChangeLog         # 자산 변화
├── TradeLog               # 거래별 통합 로그
├── BacktestDebugLog       # 전체 로그 집합
├── BacktestLogCollector   # 이벤트 구독 수집기
└── LogExporter            # CSV/JSON 내보내기
```

## 이벤트 연동

- OnBarEvent, OnSignalEvent → SignalLog
- OnDecisionEvent → DecisionTrace
- OnOrderSubmittedEvent, OnOrderFilledEvent → ExecutionTrace
- OnPositionSizeCalculatedEvent → PositionSizeCalcLog
- OnOrderRejectedEvent → OrderRejectionLog
- OnAssetChangeEvent → AssetChangeLog
- OnPositionClosedEvent → TradeLog 조립

## 사용법

```java
EventBus eventBus = new EventBus();
BacktestLogCollector collector = new BacktestLogCollector(strategy.name());
collector.attach(eventBus);

EventDrivenBacktestEngine engine = new EventDrivenBacktestEngine(config, eventBus);
engine.run(strategy, bars);

BacktestDebugLog log = collector.getLog();

// CSV (시트별 파일)
LogExporter.exportCsv(log, Path.of("build/debug_logs"));

// JSON
LogExporter.exportJson(log, Path.of("build/debug_logs/strategy.json"));
```

## CSV 출력 파일

- `{strategy}_signals.csv`
- `{strategy}_decisions.csv`
- `{strategy}_executions.csv`
- `{strategy}_position_size_calcs.csv`
- `{strategy}_order_rejections.csv`
- `{strategy}_asset_changes.csv`
- `{strategy}_trades.csv`
