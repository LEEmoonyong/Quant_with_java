# 지표 캐시 시스템 설계

## 1. 목표

1. SMA, EMA, RSI, ATR, MACD, Bollinger Band 캐싱
2. 종목별/기간별 지표 캐시
3. 전략 간 공통 지표 재사용
4. 메모리 사용량 최적화
5. 멀티스레드 환경에서 안전한 캐시 구조
6. 대용량 OHLCV 데이터 처리 성능 개선

---

## 2. 구조 개요

```
ComputationContext (bars, symbol, IndicatorService)
        │
        ├── IndicatorService
        │       │
        │       └── IndicatorCache (ConcurrentHashMap)
        │               │
        │               └── Key: IndicatorKey(type, period, params...)
        │                   Value: double[] (전체 시리즈)
        │
        └── StrategyContext (bars, index, position, ...) + IndicatorService 참조
```

---

## 3. 컴포넌트

### 3.1 IndicatorKey

캐시 키. (지표 타입, 기간, 추가 파라미터) 조합.

```
SMA(5), EMA(20), RSI(14), ATR(14)
MACD(12,26,9), BB(20, 2.0)
```

### 3.2 IndicatorCache

- `ConcurrentHashMap` 기반, 멀티스레드 안전
- `computeIfAbsent`로 중복 계산 방지
- 선택적 maxEntries로 메모리 제한
- Key → `double[]` (primitive 배열, 박싱 없음)

### 3.3 IndicatorService

- `IndicatorCache` 사용
- 전체 시리즈 계산 후 캐시, 인덱스별 조회
- 메서드: `smaAt`, `emaAt`, `rsiAt`, `atrAt`, `macdAt`, `bbAt`

### 3.4 ComputationContext

- `List<Bar> bars`
- `String symbol` (종목 ID, 다중 종목 대비)
- `IndicatorService indicatorService`
- 백테스트 1회 실행당 1개 생성, 전략 간 공유

### 3.5 StrategyContext 확장

- `IndicatorService` 필드 추가 (null 허용, 하위 호환)
- `BacktestEngine`에서 `ComputationContext`/`IndicatorService` 주입

---

## 4. 데이터 흐름

1. `StrategyComparisonService.compare()` 호출
2. `IndicatorCache`, `IndicatorService` 생성 (1회)
3. 각 전략별 `BacktestEngine.run(strategy, bars, indicatorService)` 병렬 실행
4. 동일 `bars` 참조로 캐시 공유
5. 전략이 `ctx.indicatorService().smaAt(5, i)` 호출 → 캐시 hit 또는 1회 계산

---

## 5. 메모리 최적화

- `double[]` 사용 (박싱 없음)
- 필요 시 `maxCacheEntries` 제한
- 시리즈 단위 캐싱 (인덱스별 캐시 X)

---

## 6. MACD, Bollinger Bands

- **MACD**: fast=12, slow=26, signal=9 (기본값). MACD선, 시그널선, 히스토그램 반환
- **Bollinger**: period=20, stdDev=2.0 (기본값). 상단, 중간, 하단 밴드 반환

---

## 7. 구현 파일

```
src/backtest/engine/indicator/
├── IndicatorKey.java      # 캐시 키 (seriesId, type, params)
├── IndicatorCache.java    # ConcurrentHashMap 기반 캐시
├── IndicatorService.java  # smaAt, emaAt, rsiAt, atrAt, macd, bollingerBands
└── ComputationContext.java # bars, symbol, IndicatorService
```

## 8. 사용 예

```java
// StrategyContext에 IndicatorService가 포함됨 (BacktestEngine 자동 주입)
// 전략 내에서:
double sma = ctx.indicatorService().smaAt(ctx.bars(), 20, ctx.currentIndex());
double rsi = ctx.indicatorService().rsiAt(ctx.bars(), 14, ctx.currentIndex());

// 전략 비교 시 공유 캐시 (StrategyComparisonService가 자동 처리)
// MaCrossover + RsiOversold + MaCrossover_5_20가 동일 bars에서 동일 SMA(5), SMA(20) 등 재사용
```
