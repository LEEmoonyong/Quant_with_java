# 조립형 전략(ComposedStrategy) 설계

## 1. 기존 방식 vs 새 방식

| 구분 | 기존 (단일 전략) | 새 (조립형) |
|------|------------------|-------------|
| 구조 | Strategy 타입별 클래스 (MaCrossoverStrategy, RsiOversoldStrategy 등) | EntryRule + ExitRule + Filter 조합 |
| 확장 | 새 전략마다 클래스 추가 | Rule 단위 추가 후 조합 |
| 재사용 | 낮음 (전략별 로직 중복) | 높음 (Rule 재조합) |
| API | strategyType + params | strategyType=COMPOSED + entryRule/exitRule/filters |
| 호환 | - | Strategy 인터페이스 동일, BacktestEngine 변경 없음 |

## 2. 확장 포인트

### 2.1 인터페이스

- **EntryRule**: `Signal evaluate(StrategyContext ctx)` — BUY/SHORT/HOLD
- **ExitRule**: `Signal evaluate(StrategyContext ctx)` — SELL/COVER/HOLD
- **Filter**: `boolean allow(StrategyContext ctx)` — 진입 전 허용 여부 (모두 AND)
- **RiskOverlay**: `StrategySignal apply(StrategyContext, StrategySignal)` — 신호 수정/차단

### 2.2 Rule 구현

| Rule | 타입 | 용도 |
|------|------|------|
| BreakoutEntryRule | Entry | N기간 고점 돌파 |
| BreakoutExitRule | Exit | N기간 저점 이탈 |
| MaCrossoverEntryRule | Entry | 골든크로스 |
| MaCrossoverExitRule | Exit | 데드크로스 |
| RsiOversoldEntryRule | Entry | RSI 과매도 반등 |
| RsiOverboughtExitRule | Exit | RSI 과매수 |
| AtrStopLossExitRule | Exit | ATR 기반 손절 |
| VolumeFilter | Filter | 거래량 > N일 평균×비율 |
| AboveMaFilter | Filter | 가격 > N일 이평선 |
| OrExitRule | Exit | 여러 ExitRule OR 조합 |

### 2.3 RiskOverlay

- 리스크 조건에 따라 신호 차단 또는 포지션 축소
- 기본: `RiskOverlay.passThrough()` (변경 없음)
- RiskEngine과 별도 — 전략 레벨 오버레이

## 3. ComposedStrategy 사용법

### 3.1 코드

```java
Strategy s = ComposedStrategy.builder()
    .entryRule(new BreakoutEntryRule(20))
    .exitRule(new BreakoutExitRule(20))
    .filter(new VolumeFilter(20, 1.2))
    .filter(new AboveMaFilter(200))
    .stopLossPct(0.05)
    .takeProfitPct(0.15)
    .riskOverlay(RiskOverlay.passThrough())
    .name("Breakout+Volume+AboveMA200")
    .build();
```

### 3.2 API (strategyType=COMPOSED)

```json
{
  "strategyType": "COMPOSED",
  "params": {
    "entryRule": { "type": "BREAKOUT", "params": { "lookbackPeriod": 20 } },
    "exitRule": { "type": "BREAKOUT", "params": { "lookbackPeriod": 20 } },
    "filters": [
      { "type": "VOLUME", "params": { "lookbackPeriod": 20, "minRatio": 1.2 } },
      { "type": "ABOVE_MA", "params": { "period": 200 } }
    ],
    "stopLossPct": 0.05,
    "takeProfitPct": 0.15
  }
}
```

## 4. 샘플 전략 예시

### 예1: 20일 돌파 + 거래량 필터 + 200일선 위

- Entry: BreakoutEntryRule(20)
- Exit: BreakoutExitRule(20)
- Filters: VolumeFilter(20, 1.2), AboveMaFilter(200)

### 예2: RSI 과매도 + 추세 필터 + ATR 손절

- Entry: RsiOversoldEntryRule(30, 70)
- Exit: OrExitRule(RsiOverboughtExitRule(70), AtrStopLossExitRule(2.0))
- Filter: AboveMaFilter(50)
- Sizing: AtrBasedSizing

### 예3: MA 크로스오버 + 거래량 필터

- Entry: MaCrossoverEntryRule(5, 20)
- Exit: MaCrossoverExitRule(5, 20)
- Filter: VolumeFilter(20, 1.0)

## 5. 향후 프론트/API 연동

### 5.1 프론트엔드

- 전략 타입 선택 시 `COMPOSED` 추가
- Rule 선택 UI:
  - Entry: BREAKOUT, MA_CROSSOVER, RSI_OVERSOLD
  - Exit: BREAKOUT, MA_CROSSOVER, RSI_OVERBOUGHT, ATR_STOP_LOSS
  - Filter: VOLUME, ABOVE_MA
- 각 Rule별 params 입력 폼
- Filter 다중 선택 (AND 조건)

### 5.2 API

- `StrategyParamsDto.params`에 `entryRule`, `exitRule`, `filters` 포함
- `StrategyRegistry`에 COMPOSED 메타데이터 추가 (rule 목록, param 스키마)
- `/api/strategies` 응답에 COMPOSED 및 사용 가능 Rule 목록 노출

### 5.3 확장 시 추가 작업

1. **Rule 추가**: RuleFactory에 case 추가, RuleParams 스키마 정의
2. **AndEntryRule/OrEntryRule**: 다중 진입 조건 조합
3. **RuleRegistry**: Rule 타입/파라미터 메타데이터 API
