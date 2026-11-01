# 전략 생성 (Strategy Builder) 설계

## 1. 전체 아키텍처 설계

### 1.1 개요

사용자가 UI에서 기술적 지표를 선택하고 파라미터를 조정하여 전략을 만들고, 저장 후 백테스트에 활용하는 기능.

```
┌─────────────────────────────────────────────────────────────────────────────┐
│  Frontend (React)                                                            │
│  ┌─────────────────┐  ┌──────────────────────────────────────────────────┐  │
│  │ StrategiesPage  │  │ StrategyBuilderPage                              │  │
│  │ - Built-in 목록 │  │ - Entry/Exit/Filter Rule 추가                    │  │
│  │ - User 목록     │  │ - 지표별 period, threshold, condition 설정       │  │
│  └────────┬────────┘  │ - AND/OR 조합                                    │  │
│           │           └─────────────────────┬────────────────────────────┘  │
│           └─────────────────────────────────┼──────────────────────────────┘
│                                             │ API: /strategies, /strategies/user
└─────────────────────────────────────────────┼─────────────────────────────────┘
                                              ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│  Backend (Spring Boot)                                                       │
│  ┌────────────────────┐  ┌────────────────────┐  ┌───────────────────────┐  │
│  │ StrategyController │  │ UserStrategyService│  │ StrategyFactory       │  │
│  │ - GET /strategies  │  │ - 저장/조회/수정   │  │ - create(BUILDER,def) │  │
│  │ - CRUD user        │  │ - JSON 파일 저장   │  │ - RuleEngine 연결     │  │
│  └─────────┬──────────┘  └─────────┬──────────┘  └───────────┬───────────┘  │
│            │                       │                          │              │
│            └───────────────────────┴──────────────────────────┘              │
│                                    │                                         │
│                                    ▼                                         │
│  ┌──────────────────────────────────────────────────────────────────────┐   │
│  │ RuleEngine + IndicatorFactory + ComposedStrategy                      │   │
│  │ JSON Rule 정의 → EntryRule/ExitRule/Filter 인스턴스 → Strategy        │   │
│  └──────────────────────────────────────────────────────────────────────┘   │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 1.2 데이터 흐름

1. **전략 생성**: 사용자가 Entry/Exit/Filter Rule을 조합 → `UserStrategyDefinition` JSON
2. **전략 저장**: `UserStrategyService.save()` → `strategies/user/*.json` 파일
3. **전략 목록**: `GET /strategies` → built-in + user 전략 병합
4. **백테스트 실행**: `strategyType: "BUILDER"` + `params: { strategyId }` → StrategyFactory가 정의 로드 후 ComposedStrategy 생성

---

## 2. 필요한 클래스 구조

### 2.1 패키지 구조

```
backtest/
├── api/
│   ├── controller/
│   │   ├── StrategyController.java      # 확장: GET /strategies/user, CRUD
│   │   └── (기존)
│   ├── dto/
│   │   ├── UserStrategyDto.java         # 저장/조회용 DTO
│   │   ├── RuleDefinitionDto.java       # Rule JSON 스키마
│   │   └── (기존)
│   └── service/
│       ├── UserStrategyService.java     # JSON 파일 저장/로드
│       ├── StrategyFactory.java         # 확장: BUILDER 타입 처리
│       └── RuleEngine.java              # 신규: RuleDefinition → Rule 인스턴스
├── engine/
│   ├── indicator/
│   │   ├── IndicatorFactory.java        # 신규: indicator 이름 → 값 계산
│   │   └── IndicatorType.java           # 신규: enum 또는 레지스트리
│   ├── rule/
│   │   ├── CompositeEntryRule.java      # 신규: AND/OR 조합
│   │   ├── CompositeExitRule.java       # 신규: AND/OR 조합
│   │   └── CompositeFilter.java         # 신규: AND/OR 조합
│   └── (기존 ComposedStrategy, EntryRule, ExitRule, Filter)
└── builder/
    └── UserStrategyDefinition.java      # 전략 정의 모델 (JSON 직렬화)
```

### 2.2 핵심 모델: UserStrategyDefinition

```java
// backtest/builder/UserStrategyDefinition.java

public record UserStrategyDefinition(
    String id,                    // UUID
    String name,                  // 사용자 지정 이름
    String description,           // 선택
    List<RuleDefinition> entryRules,
    RuleCombineMode entryCombine, // AND | OR
    List<RuleDefinition> exitRules,
    RuleCombineMode exitCombine,
    List<RuleDefinition> filters,
    RuleCombineMode filterCombine,
    double stopLossPct,
    double takeProfitPct,
    double trailingStopPct,       // 0이면 미사용
    long createdAt,
    long updatedAt
) {}

public record RuleDefinition(
    String indicator,             // RSI, SMA, MACD, ATR, VOLUME 등
    Map<String, Object> params,   // period, value, maType 등
    String condition              // "<", ">", "crossover", "crossunder", "price_above", ...
) {}

public enum RuleCombineMode { AND, OR }
```

### 2.3 RuleEngine

```java
// backtest/api/service/RuleEngine.java

public final class RuleEngine {

    public static EntryRule buildEntryRule(List<RuleDefinition> rules, RuleCombineMode mode);
    public static ExitRule buildExitRule(List<RuleDefinition> rules, RuleCombineMode mode);
    public static Filter buildFilter(List<RuleDefinition> rules, RuleCombineMode mode);

    // 단일 RuleDefinition → Rule 로직 (내부)
    private static EntryRule toEntryRule(RuleDefinition def);
    private static ExitRule toExitRule(RuleDefinition def);
    private static Filter toFilter(RuleDefinition def);
}
```

### 2.4 IndicatorFactory

```java
// backtest/engine/indicator/IndicatorFactory.java

public final class IndicatorFactory {

    /**
     * 지표 값 계산. ctx.bars(), ctx.index() 사용.
     * 확장: 새 지표는 register("MACD", (bars, idx, params) -> ...)로 추가
     */
    public static double compute(String indicator, StrategyContext ctx, Map<String, Object> params);

    // 지원: RSI, SMA, EMA, MACD_LINE, MACD_SIGNAL, MACD_HIST, ATR, HIGHEST, LOWEST, VOLUME_AVG
}
```

### 2.5 Condition 처리

| condition     | 의미                    | 예시 (Entry)                |
|---------------|-------------------------|-----------------------------|
| `<`           | indicator < value       | RSI < 30                    |
| `>`           | indicator > value       | RSI > 70                    |
| `crossover`   | 이전 < 기준, 현재 > 기준 | SMA(5) cross above SMA(20)  |
| `crossunder`  | 이전 > 기준, 현재 < 기준 | SMA(5) cross below SMA(20)  |
| `price_above` | close > indicator       | Price > SMA(200)            |
| `price_below` | close < indicator       | Price < SMA(200)            |
| `stop_loss`   | Exit 전용               | 손절 퍼센트                  |
| `take_profit` | Exit 전용               | 익절 퍼센트                  |
| `trailing_stop` | Exit 전용             | Trailing stop 퍼센트         |

---

## 3. 프론트엔드 UI 구조

### 3.1 탭 구조

```
[전략 목록] [전략 생성 (Strategy Builder)] [단일 백테스트] ...
```

- **전략 목록**: built-in / user 구분 표시, user는 수정·삭제 버튼
- **전략 생성**: Strategy Builder 전용 페이지

### 3.2 StrategyBuilderPage 레이아웃

```
┌─────────────────────────────────────────────────────────────────────────────┐
│  전략 생성 (Strategy Builder)                                                │
├─────────────────────────────────────────────────────────────────────────────┤
│  전략 이름: [________________]  설명: [________________] (선택)               │
├─────────────────────────────────────────────────────────────────────────────┤
│  Entry Rules                                           [AND ▼] [+ 추가]     │
│  ┌─────────────────────────────────────────────────────────────────────┐   │
│  │ 1. [RSI        ▼] period [14] condition [<    ▼] value [30]  [삭제]  │   │
│  │ 2. [SMA Crossover ▼] short [5] long [20] condition [crossover▼] [삭제]│   │
│  └─────────────────────────────────────────────────────────────────────┘   │
├─────────────────────────────────────────────────────────────────────────────┤
│  Exit Rules                                            [OR ▼]  [+ 추가]     │
│  ┌─────────────────────────────────────────────────────────────────────┐   │
│  │ 1. [Stop Loss  ▼] value [5] %                              [삭제]   │   │
│  │ 2. [Take Profit▼] value [15] %                             [삭제]   │   │
│  │ 3. [RSI Overbought] period [14] condition [>] value [70]    [삭제]   │   │
│  └─────────────────────────────────────────────────────────────────────┘   │
├─────────────────────────────────────────────────────────────────────────────┤
│  Filters                                             [AND ▼]  [+ 추가]     │
│  ┌─────────────────────────────────────────────────────────────────────┐   │
│  │ 1. [Price Above SMA ▼] period [200]                        [삭제]   │   │
│  │ 2. [Volume Filter   ▼] period [20] minRatio [1]             [삭제]   │   │
│  └─────────────────────────────────────────────────────────────────────┘   │
├─────────────────────────────────────────────────────────────────────────────┤
│  손절 % [5]  익절 % [15]  트레일링스탑 % [0 = 미사용]                        │
├─────────────────────────────────────────────────────────────────────────────┤
│  [저장]  [바로 백테스트]  [초기화]                                            │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 3.3 컴포넌트 분리

```
StrategyBuilderPage.tsx
├── StrategyNameSection       # 이름, 설명
├── RuleSection               # Entry/Exit/Filter 각각
│   ├── RuleList              # Rule 카드 리스트
│   └── RuleCard              # 지표 선택, 파라미터, 조건, 삭제
│       └── RuleParamEditor   # 지표별 파라미터 (period, value, maType 등)
├── RiskParamsSection         # 손절, 익절, 트레일링스탑
└── ActionButtons             # 저장, 백테스트, 초기화
```

### 3.4 지표별 UI 스키마 (프론트)

```typescript
// indicatorSchema.ts

export const ENTRY_INDICATORS = [
  { id: 'SMA_CROSSOVER', label: 'SMA Crossover', params: ['shortPeriod', 'longPeriod'], condition: ['crossover', 'crossunder'] },
  { id: 'RSI', label: 'RSI', params: ['period'], condition: ['<', '>', 'crossover', 'crossunder'] },
  { id: 'BREAKOUT', label: 'Breakout', params: ['lookbackPeriod'], condition: ['breakout_high', 'breakout_low'] },
  { id: 'MACD_CROSS', label: 'MACD Cross', params: ['fastPeriod', 'slowPeriod', 'signalPeriod'], condition: ['crossover', 'crossunder'] },
];

export const EXIT_INDICATORS = [
  { id: 'STOP_LOSS', label: 'Stop Loss', params: ['value'], condition: [] },
  { id: 'TAKE_PROFIT', label: 'Take Profit', params: ['value'], condition: [] },
  { id: 'TRAILING_STOP', label: 'Trailing Stop', params: ['value'], condition: [] },
  { id: 'RSI', label: 'RSI Overbought', params: ['period'], condition: ['>'] },
  { id: 'SMA_CROSSOVER', label: 'MA Crossover', params: ['shortPeriod', 'longPeriod'], condition: ['crossunder'] },
  { id: 'ATR_STOP', label: 'ATR Stop', params: ['period', 'multiplier'], condition: [] },
];

export const FILTER_INDICATORS = [
  { id: 'PRICE_ABOVE_SMA', label: 'Price Above SMA', params: ['period'], condition: [] },
  { id: 'VOLUME', label: 'Volume Filter', params: ['lookbackPeriod', 'minRatio'], condition: [] },
  { id: 'VOLATILITY', label: 'Volatility Filter', params: ['atrPeriod', 'maxAtrPct'], condition: [] },
];
```

---

## 4. 전략 저장 구조

### 4.1 저장 방식: JSON 파일

**권장**: JSON 파일 저장 (DB 없이 단순 구현, 나중에 DB 전환 가능)

```
project_root/
└── strategies/
    └── user/
        ├── {uuid1}.json
        ├── {uuid2}.json
        └── ...
```

### 4.2 파일 형식

```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "name": "RSI Reversion",
  "description": "RSI 과매도 매수, 과매수 매도",
  "entryRules": [
    { "indicator": "RSI", "params": { "period": 14 }, "condition": "<", "value": 30 }
  ],
  "entryCombine": "AND",
  "exitRules": [
    { "indicator": "RSI", "params": { "period": 14 }, "condition": ">", "value": 55 },
    { "indicator": "STOP_LOSS", "params": { "value": 5 }, "condition": "stop_loss" }
  ],
  "exitCombine": "OR",
  "filters": [
    { "indicator": "PRICE_ABOVE_SMA", "params": { "period": 200 }, "condition": "price_above" }
  ],
  "filterCombine": "AND",
  "stopLossPct": 5,
  "takeProfitPct": 15,
  "trailingStopPct": 0,
  "createdAt": 1709827200000,
  "updatedAt": 1709913600000
}
```

### 4.3 Built-in vs User 구분

| 구분     | 소스                    | 수정/삭제 |
|----------|-------------------------|-----------|
| Built-in | StrategyRegistry (코드) | 불가      |
| User     | strategies/user/*.json  | 가능      |

StrategyController:
- `GET /strategies` → StrategyRegistry.getAll() + UserStrategyService.list()
- `GET /strategies/user` → UserStrategyService.list()
- `POST /strategies/user` → UserStrategyService.save()
- `PUT /strategies/user/{id}` → UserStrategyService.update()
- `DELETE /strategies/user/{id}` → UserStrategyService.delete()

---

## 5. 백테스트 엔진 연결 방법

### 5.1 StrategyFactory 확장

```java
case "BUILDER" -> {
    String strategyId = (String) params.get("strategyId");
    UserStrategyDefinition def = userStrategyService.getById(strategyId);
    return StrategyBuilder.fromDefinition(def);
}
```

### 5.2 StrategyBuilder (RuleEngine 활용)

```java
// backtest/builder/StrategyBuilder.java

public final class StrategyBuilder {

    public static Strategy fromDefinition(UserStrategyDefinition def) {
        EntryRule entry = RuleEngine.buildEntryRule(def.entryRules(), def.entryCombine());
        ExitRule exit = RuleEngine.buildExitRule(def.exitRules(), def.exitCombine());
        List<Filter> filters = RuleEngine.buildFilters(def.filters(), def.filterCombine());

        return ComposedStrategy.builder()
            .entryRule(entry)
            .exitRule(exit)
            .filters(filters)
            .stopLossPct(def.stopLossPct() / 100.0)
            .takeProfitPct(def.takeProfitPct() / 100.0)
            .name(def.name())
            .build();
    }
}
```

### 5.3 RuleEngine → 기존 Rule 매핑

| RuleDefinition                    | 기존 Rule 클래스       | 비고                        |
|-----------------------------------|------------------------|-----------------------------|
| RSI + < + 30                      | RsiOversoldEntryRule   | 또는 새 GenericIndicatorRule |
| RSI + > + 70 (Exit)               | RsiOverboughtExitRule  |                             |
| SMA + crossover                   | MaCrossoverEntryRule   |                             |
| BREAKOUT                          | BreakoutEntryRule      |                             |
| STOP_LOSS                         | ComposedStrategy 내부  | stopLossPct 적용            |
| PRICE_ABOVE_SMA                   | AboveMaFilter          |                             |
| VOLUME                            | VolumeFilter           |                             |

**새 Rule 추가 시**: `GenericIndicatorRule`을 도입하면 indicator + condition + value 조합을 런타임에 처리 가능. 확장성 우선이면 GenericIndicatorRule 사용 권장.

---

## 6. 확장성 설계

### 6.1 새 기술적 지표 추가

1. `Indicators.java`에 계산 로직 추가
2. `IndicatorFactory`에 `register("NEW_INDICATOR", ...)` 등록
3. `RuleEngine`에서 해당 indicator 처리 분기 추가
4. 프론트 `indicatorSchema`에 항목 추가

### 6.2 새 Rule 추가

1. `RuleEngine.toEntryRule()` / `toExitRule()` / `toFilter()`에 case 추가
2. 필요 시 새 Rule 클래스 구현 (예: `MacdCrossEntryRule`)
3. 프론트 스키마에 추가

### 6.3 전략 공유 / 마켓플레이스 (향후)

- `UserStrategyDefinition`에 `visibility`, `author`, `tags` 필드 추가
- Export/Import API: JSON 다운로드, 업로드
- 마켓플레이스는 별도 서비스/DB 테이블로 확장

### 6.4 자동 최적화 (향후)

- `UserStrategyDefinition`에서 `params`를 변수로 표시 (예: `"period": { "min": 10, "max": 30 }`)
- OptimizationController가 BUILDER 전략 + 파라미터 그리드 지원

---

## 7. 구현 단계 제안

### Phase 1: 백엔드 핵심 (1–2일)
1. `UserStrategyDefinition`, `RuleDefinition` 모델 클래스
2. `UserStrategyService` (JSON 파일 CRUD)
3. `RuleEngine` - 기존 RuleFactory와 연동, RuleDefinition → EntryRule/ExitRule/Filter
4. `StrategyBuilder.fromDefinition()`
5. `StrategyFactory`에 BUILDER 케이스 추가
6. `StrategyController` - GET /strategies (built-in + user), CRUD /strategies/user

### Phase 2: 신규 Rule/지표 (1일)
1. MACD Cross Entry/Exit Rule
2. Trailing Stop Exit Rule (또는 ComposedStrategy 확장)
3. Volatility Filter (ATR 기반)
4. `CompositeEntryRule`, `CompositeExitRule`, `CompositeFilter` (AND/OR)

### Phase 3: 프론트엔드 (1–2일)
1. `StrategyBuilderPage` 생성
2. `RuleCard`, `RuleParamEditor` 컴포넌트
3. 지표 스키마 및 동적 폼
4. 저장/로드 API 연동
5. 전략 목록에 user 전략 표시, 수정/삭제

### Phase 4: 통합 테스트 (0.5일)
1. Strategy Builder에서 전략 저장 → 백테스트 실행
2. 기존 Backtest/Compare/Optimization 페이지에서 BUILDER 전략 선택

---

## 8. API 명세 (추가)

| Method | Path | 설명 |
|--------|------|------|
| GET | `/api/strategies` | 전체 전략 (built-in + user), `source: "builtin"|"user"` 필드 포함 |
| GET | `/api/strategies/user` | user 전략만 |
| GET | `/api/strategies/user/{id}` | user 전략 상세 |
| POST | `/api/strategies/user` | user 전략 저장 |
| PUT | `/api/strategies/user/{id}` | user 전략 수정 |
| DELETE | `/api/strategies/user/{id}` | user 전략 삭제 |

### POST /api/strategies/user 요청 예시

```json
{
  "name": "RSI Reversion",
  "description": "RSI 과매도 매수",
  "entryRules": [
    { "indicator": "RSI", "params": { "period": 14 }, "condition": "<", "value": 30 }
  ],
  "entryCombine": "AND",
  "exitRules": [
    { "indicator": "RSI", "params": { "period": 14 }, "condition": ">", "value": 55 }
  ],
  "exitCombine": "OR",
  "filters": [],
  "filterCombine": "AND",
  "stopLossPct": 5,
  "takeProfitPct": 15,
  "trailingStopPct": 0
}
```
