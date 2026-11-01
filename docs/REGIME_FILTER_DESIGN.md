# 시장 레짐 필터 설계

## 개요

시장 레짐(regime)에 따라 전략을 전환하는 시스템.

| 레짐 | 적용 전략 |
|------|----------|
| BULL | 추세추종 |
| SIDEWAYS | Mean reversion |
| BEAR | 현금 비중 확대 또는 숏 전략 |
| HIGH_VOLATILITY | 현금 유지 |
| UNKNOWN | 기본(fallback) 전략 |

## 구조

```
backtest.engine.regime/
├── RegimeDetector       # 레짐 감지 인터페이스
├── RegimeDetectorInput  # 벤치마크, breadth 등 입력
├── CompositeRegimeDetector  # MA slope, volatility, benchmark, breadth 기반
├── StrategySelector     # 레짐 → 전략 매핑
├── MapBasedStrategySelector
├── RegimeAwareStrategy  # detector + selector 래퍼 (Strategy 구현)
└── IndicatorServiceAdapter  # IndicatorService → IndicatorSource
```

## 지표 기반 레짐 분류

### 1. MA Slope
- `(MA_now - MA_n기간전) / MA_n기간전`
- 양수 → BULL, 음수 → BEAR, 근접 → SIDEWAYS

### 2. Volatility
- ATR/Price 또는 수익률 표준편차
- 임계 초과 → HIGH_VOLATILITY

### 3. Benchmark Trend
- 벤치마크 종가 vs MA
- 상단 → BULL, 하단 → BEAR

### 4. Breadth
- advance/decline 비율
- >1.2 → 상승 폭 넓음, <0.8 → 하락 폭 넓음

## 사용 예

```java
RegimeDetector detector = CompositeRegimeDetector.builder()
    .maPeriod(20)
    .volatilityThreshold(0.03)
    .build();

StrategySelector selector = StrategySelector.defaultMapping(
    trendStrategy,      // BULL
    meanReversionStrategy,  // SIDEWAYS
    shortStrategy,      // BEAR (null이면 fallback)
    fallback            // HIGH_VOL, UNKNOWN
);

Strategy regimeAware = StrategySelector.wrap(detector, selector, 
    RegimeDetectorInput.empty(), fallback);

engine.run(regimeAware, bars, indicatorService);
```

## BacktestEngine 연동

`RegimeAwareStrategy`가 `Strategy`를 구현하므로 엔진 수정 없이 그대로 전달 가능.
