# 시장 데이터 이벤트 설계

## 개요

Bar 외 CorporateAction, MarketEvent 구조로 시장 데이터 현실성 강화.

## 지원 이벤트

| 구분 | 타입 | 설명 |
|------|------|------|
| 1. 배당 | CorporateAction.Dividend | exDate, payDate, amountPerShare |
| 2. 액면분할 | CorporateAction.StockSplit | exDate, ratio (2.0=2-for-1) |
| 3. 거래정지 | MarketEvent.TradingHalt | startTime, endTime, reason |
| 4. 상장폐지 | MarketEvent.Delisting | delistDate, reason |
| 5. 종목 교체 | MarketEvent.SymbolChange | oldSymbol, newSymbol, effectiveDate |
| 6. 결측 구간 | MissingDataGap | start/end index, GapHandling (SKIP_BARS, FILL_PREVIOUS_CLOSE, INTERPOLATE) |

## 클래스 구조

```
backtest.engine.data/
├── CorporateAction      # sealed: Dividend, StockSplit
├── MarketEvent          # sealed: TradingHalt, Delisting, SymbolChange
├── MissingDataGap       # 결측 구간 + GapHandling
└── MarketDataContext    # bars + actions + events + gaps 통합
```

## MarketDataContext API

- `dividendAt(barIndex)`, `splitAt(barIndex)` - 해당 바에서의 기업 행사
- `isHaltedAt(barIndex)` - 거래정지 여부
- `isDelistingBar(barIndex)` - 상장폐지 봉 여부
- `symbolChangeAt(barIndex)` - 종목 교체
- `resolvedBars(handling)`, `resolvedBarsExcludingSkips(handling)` - 결측 처리된 바 시퀀스
- `toBarMetadataList()` - 기존 엔진용 BarMetadata 리스트 (Delisting 기반)

## 엔진 연동

### EventDrivenBacktestEngineWithMarketData

```java
MarketDataContext ctx = MarketDataContext.builder()
    .bars(bars)
    .symbol("AAPL")
    .corporateActions(List.of(dividend, split))
    .marketEvents(List.of(halt, delist))
    .gaps(List.of(gap))
    .build();

EventDrivenBacktestEngineWithMarketData engine = new EventDrivenBacktestEngineWithMarketData(config);
BacktestResult result = engine.run(strategy, ctx);
```

- `resolvedBarsExcludingSkips`로 결측 처리된 바 사용
- `toBarMetadataList()`로 Delisting 정보 전달
- `isHaltedAt(i)`로 거래정지 시 해당 바 스킵 (신호/주문 생략)

### EventDrivenBacktestEngine 확장

- `run(..., IntPredicate skipBar)` 추가
- `skipBar.test(i) == true` → 해당 바에서 신호/주문 생략 (거래정지 시뮬레이션)
