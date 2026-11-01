# Strategy Builder Rules 확장 설계

## 1. 현재 구조 문제점

### 1.1 한계
- **Entry 3개, Exit 6개** 수준으로 옵션 부족
- **RuleEngine**: switch-case 기반 하드코딩, 규칙 추가 시마다 분기 추가
- **RuleFactory**: 별도 클래스로 분리되어 있으나 RuleEngine과 중복
- **Rule 클래스**: 규칙마다 별도 클래스 (MaCrossoverEntryRule, RsiOversoldEntryRule 등) → 60개 규칙이면 60개 클래스
- **Indicators.java**: SMA, EMA, RSI, ATR, MACD, Bollinger만 있음. Stochastic, ADX, CCI, OBV, ROC 등 미지원
- **조건 표현**: `indicator` + `condition` + `value` 수준으로 단순. `operator`, `lookback`, `confirmation bars` 등 미지원

### 1.2 기존 구조
```
RuleDefinition(indicator, params, condition, value)
    → RuleEngine.toEntryRule() / toExitRule() switch(indicator)
    → 구체 Rule 클래스 인스턴스
```

---

## 2. 개선 설계

### 2.1 핵심 패턴: 데이터 주도 + 제네릭 규칙

```
RuleDefinition (JSON)
    ↓
RuleTypeRegistry (type → schema, indicator, operator)
    ↓
RuleEvaluator (GenericIndicatorRule 또는 커스텀 Rule)
    ↓
IndicatorCalculator (indicator name → value)
    ↓
Signal / boolean
```

### 2.2 새 클래스 구조

| 클래스 | 역할 |
|--------|------|
| `ConditionOperator` | enum: GT, LT, GTE, LTE, CROSSES_ABOVE, CROSSES_BELOW |
| `IndicatorCalculator` | interface: `double compute(String indicator, StrategyContext ctx, Map params)` |
| `IndicatorCalculatorRegistry` | indicator name → calculator 등록 |
| `RuleTypeDefinition` | rule type, category, indicator, operator, param schema, entry/exit 구분 |
| `RuleTypeRegistry` | 사용 가능 Rule 목록 (API/UI용) |
| `GenericIndicatorEntryRule` | indicator + operator + value → Signal |
| `GenericIndicatorExitRule` | 동일, Exit용 |
| `RuleEvaluatorFactory` | RuleDefinition → EntryRule/ExitRule (기존 RuleEngine 역할 통합) |

### 2.3 RuleDefinition 확장 (하위 호환)

```json
{
  "indicator": "RSI_OVERSOLD_REVERSAL",
  "params": { "period": 14, "threshold": 30 },
  "condition": "crossesAbove",
  "value": 30,
  "lookback": 1,
  "confirmationBars": 0,
  "enabled": true
}
```

기존 `indicator` 필드에 rule type ID 사용 (RSI, SMA_CROSSOVER 등). `operator`는 `condition`으로 유지.

---

## 3. Entry Rules 최종 목록 (32개)

### 3.1 Trend / Moving Average (6)
| ID | 라벨 | params | operator |
|----|------|--------|----------|
| SMA_CROSSOVER | SMA Crossover | shortPeriod, longPeriod, maType | crossover |
| EMA_CROSSOVER | EMA Crossover | shortPeriod, longPeriod | crossover |
| PRICE_CROSSES_ABOVE_SMA | Price crosses above SMA | period, maType | crossesAbove |
| PRICE_CROSSES_ABOVE_EMA | Price crosses above EMA | period | crossesAbove |
| GOLDEN_CROSS | Golden cross (50/200) | - | crossover |
| PRICE_ABOVE_MA_TREND | Price above MA (trend filter) | period | gt |

### 3.2 Momentum (6)
| ID | 라벨 | params | operator |
|----|------|--------|----------|
| RSI_OVERSOLD_REVERSAL | RSI oversold reversal | period, oversold, overbought | crossesAbove |
| RSI_CENTERLINE_CROSS_UP | RSI centerline cross up | period | crossesAbove |
| STOCH_OVERSOLD_REBOUND | Stochastic oversold rebound | kPeriod, dPeriod, oversold | crossesAbove |
| STOCH_K_CROSSES_ABOVE_D | Stoch %K crosses above %D | kPeriod, dPeriod | crossesAbove |
| MACD_CROSSES_ABOVE_SIGNAL | MACD cross above signal | fast, slow, signal | crossesAbove |
| MACD_CROSSES_ABOVE_ZERO | MACD crosses above zero | fast, slow | crossesAbove |

### 3.3 Mean Reversion (3)
| ID | 라벨 | params | operator |
|----|------|--------|----------|
| BOLLINGER_LOWER_REBOUND | BB lower band rebound | period, stdDev | touchesLowerRebound |
| CCI_CROSSES_ABOVE_100 | CCI crosses above -100 | period | crossesAbove |
| CCI_CROSSES_ABOVE_ZERO | CCI crosses above 0 | period | crossesAbove |

### 3.4 Volatility (3)
| ID | 라벨 | params | operator |
|----|------|--------|----------|
| BOLLINGER_SQUEEZE_BREAKOUT | Bollinger squeeze breakout | period, stdDev, squeezeLength | breakout |
| ATR_EXPANSION_BREAKOUT | ATR expansion breakout | atrPeriod, expansionRatio | gt |
| ADX_TREND_STRENGTH | ADX trend strength | period, threshold | gt |

### 3.5 Breakout / Range (5)
| ID | 라벨 | params | operator |
|----|------|--------|----------|
| DONCHIAN_BREAKOUT | Donchian breakout | lookbackPeriod | breakout |
| N_DAY_BREAKOUT_20 | 20-day breakout | - | breakout |
| N_DAY_BREAKOUT_55 | 55-day breakout | - | breakout |
| BREAKOUT | Generic breakout | lookbackPeriod | breakout |
| HIGHER_HIGH_BREAKOUT | Higher high breakout | lookbackPeriod | breakout |

### 3.6 Volume (4)
| ID | 라벨 | params | operator |
|----|------|--------|----------|
| VOLUME_SPIKE_BREAKOUT | Volume spike | lookbackPeriod, minRatio | gt |
| OBV_RISING | OBV rising | lookbackPeriod | gt |
| CMF_POSITIVE | CMF positive inflow | period | gt |
| MFI_OVERSOLD_REVERSAL | MFI oversold reversal | period, oversold | crossesAbove |

### 3.7 Price Action (3)
| ID | 라벨 | params | operator |
|----|------|--------|----------|
| INSIDE_BAR_BREAKOUT | Inside bar breakout | - | breakout |
| ROC_TURNS_POSITIVE | ROC turns positive | period | crossesAbove |
| MOMENTUM_ABOVE_THRESHOLD | Momentum above threshold | period, threshold | gt |

### 3.8 기타 (2)
| ID | 라벨 | params | operator |
|----|------|--------|----------|
| SUPERTREND_BULLISH | Supertrend bullish flip | period, multiplier | flip |
| PARABOLIC_SAR_BULLISH | Parabolic SAR bullish | acceleration, max | flip |

---

## 4. Exit Rules 최종 목록 (32개)

### 4.1 고정/비율 (4)
| ID | 라벨 | params |
|----|------|--------|
| STOP_LOSS | Fixed stop loss | value (pct) |
| TAKE_PROFIT | Fixed take profit | value (pct) |
| TRAILING_STOP | Trailing stop | value (pct) |
| ATR_TRAILING_STOP | ATR trailing stop | atrPeriod, multiplier |

### 4.2 지표 기반 (12)
| ID | 라벨 | params | operator |
|----|------|--------|----------|
| RSI_OVERBOUGHT | RSI overbought | period, overbought | gt |
| RSI_DROPS_BELOW | RSI drops below | period, threshold | lt |
| STOCH_OVERBOUGHT_CROSS | Stoch overbought cross down | kPeriod, dPeriod | crossesBelow |
| MACD_BEARISH_CROSS | MACD bearish crossover | fast, slow, signal | crossesBelow |
| MACD_BELOW_ZERO | MACD below zero | fast, slow | lt |
| MA_CROSS_DOWN | MA cross down | shortPeriod, longPeriod | crossunder |
| PRICE_CLOSES_BELOW_SMA | Price closes below SMA | period | lt |
| PRICE_CLOSES_BELOW_EMA | Price closes below EMA | period | lt |
| BOLLINGER_UPPER_TOUCH | BB upper band touch | period, stdDev | touchesUpper |
| CCI_DROPS_BELOW_100 | CCI drops below 100 | period | lt |
| CCI_DROPS_BELOW_ZERO | CCI drops below 0 | period | lt |
| MFI_OVERBOUGHT | MFI overbought | period, overbought | gt |

### 4.3 ATR/변동성 (3)
| ID | 라벨 | params |
|----|------|--------|
| ATR_STOP | ATR stop | atrPeriod, multiplier |
| CHANDELIER_EXIT | Chandelier exit | atrPeriod, multiplier |

### 4.4 Breakout/채널 (3)
| ID | 라벨 | params |
|----|------|--------|
| DONCHIAN_BREAKDOWN | Donchian breakdown | lookbackPeriod |
| BREAKOUT_FAILURE | Breakout failure | lookbackPeriod |
| BREAKOUT | Breakout reversal | lookbackPeriod |

### 4.5 추세 (4)
| ID | 라벨 | params |
|----|------|--------|
| SUPERTREND_BEARISH | Supertrend bearish flip | period, multiplier |
| PARABOLIC_SAR_BEARISH | Parabolic SAR bearish | acceleration, max |
| ADX_WEAK_TREND | ADX weak trend | period, threshold |

### 4.6 거래량 (2)
| ID | 라벨 | params |
|----|------|--------|
| OBV_BREAKDOWN | OBV breakdown | lookbackPeriod |
| VOLUME_EXHAUSTION | Volume exhaustion | lookbackPeriod, ratio |

### 4.7 시간/기타 (4)
| ID | 라벨 | params |
|----|------|--------|
| MAX_BARS_HOLDING | Max bars holding | maxBars |
| TIME_BASED_EXIT | Time-based exit | holdingBars |
| PRICE_CLOSES_BELOW_VWAP | Close below VWAP | - |
| SUPPORT_BREAKDOWN | Support breakdown | lookbackPeriod |

---

## 5. 구현 완료 내역 (2025-03)

### Phase 1 완료
1. `ConditionOperator` enum
2. `IndicatorCalculator` interface + `IndicatorCalculatorImpl` (Indicators 래핑)
3. `GenericIndicatorEntryRule`, `GenericIndicatorExitRule`
4. `RuleDefinition`에 `enabled` 필드 추가 (선택)
5. Indicators.java 확장: Stochastic, ROC, ADX, CCI, OBV

### Phase 2: Rule 확장 (1차 배치)
- Entry: 기존 3 + 신규 12 = 15개
- Exit: 기존 6 + 신규 12 = 18개
- RuleEngine 확장

### Phase 3: 2차 배치
- Entry +15, Exit +14 → 30+ each

### Phase 4: UI
- indicatorSchema.ts 확장, 카테고리별 그룹

---

## 6. 하위 호환

- 기존 `indicator`: RSI, SMA_CROSSOVER, BREAKOUT, STOP_LOSS 등 그대로 사용
- RuleDefinition JSON: `indicator` + `params` + `condition` + `value` 유지
- 신규 rule은 새 `indicator` ID 추가 (예: RSI_CENTERLINE_CROSS_UP)
- RuleEngine: 기존 케이스 유지, default에서 GenericRule 시도
