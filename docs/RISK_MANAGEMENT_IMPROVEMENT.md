# 리스크 관리 로직 개선 설계

## 1. 기존 구조 문제점

| 문제 | 설명 |
|------|------|
| **설정 분산** | RiskEngineBuilder가 DTO 기반으로 규칙 추가. 규칙 조합을 코드에서 직접 제어하기 어려움 |
| **일일 손실** | DailyLossLimitRule은 금액(amount)만 지원. 초기자본 대비 % 한도 미지원 |
| **변동성 급등** | VolatilitySpikeRule은 절대 임계값만 사용. "기간 대비 급등" 비교(현재 vol vs N일 평균) 미지원 |
| **포지션 수** | 포지션 수 상한 규칙 없음. 다중 종목/포트폴리오 확장 시 필요 |
| **종목/섹터 집중도** | RiskContext가 단일 symbol만 가짐. 섹터별/종목별 비중 제한 확장 포인트 없음 |
| **규칙 우선순위** | evaluate 시 첫 번째 BLOCK_ENTRY 등에서 즉시 반환. 규칙별 우선순위/조합 제어 불가 |

## 2. 새 구조

### 2.1 규칙 조합형 구조 (유지·강화)

기존 `RiskRule` 인터페이스 유지. `RiskEngine.addRule()`로 규칙 조합. 하드코딩 없이 `RiskConfig` 플루언트 빌더로 구성.

### 2.2 추가/개선 규칙

| 규칙 | 역할 | RiskDecision |
|------|------|--------------|
| DailyLossLimitRule | 기존 유지 (금액 한도) | BLOCK_ENTRY |
| DailyLossLimitPctRule | **신규** 초기자본 대비 % 한도 | BLOCK_ENTRY |
| ConsecutiveLossLimitRule | 기존 유지 | BLOCK_ENTRY |
| PortfolioMddLimitRule | 기존 유지. MDD 초과 시 진입 차단 또는 FORCE_EXIT | BLOCK_ENTRY / FORCE_EXIT |
| CircuitBreakerRule | 기존 유지. MDD/일손실 임계 시 전체 중지 | CIRCUIT_BREAKER |
| VolatilitySpikeRule | 기존 유지 (절대 임계) | BLOCK_ENTRY |
| VolatilitySpikeRelativeRule | **신규** 현재 vol > baseline × multiplier 시 진입 차단 | BLOCK_ENTRY |
| MaxPositionCountRule | **신규** 포지션 수 상한 | BLOCK_ENTRY |
| ConcentrationLimitRule | **확장 포인트** 종목/섹터 집중도. provider 없으면 ALLOW | BLOCK_ENTRY |

### 2.3 RiskContext 확장

- `positionCount`: 현재 보유 포지션 수 (단일 종목: 0 또는 1)
- `baselineVolatility`: 비교용 N일 평균 변동성 (RiskEngine에서 lookback 기반 산출)
- `concentrationProvider`: 종목/섹터 비중 제공용 확장 포인트 (optional)

### 2.4 집중도 확장 포인트

```java
public interface ConcentrationProvider {
    Map<String, Double> symbolWeights();  // symbol -> 비중(0~1)
    Map<String, Double> sectorWeights();  // sector -> 비중(0~1)
}

// RiskContext에 optional concentrationProvider
// ConcentrationLimitRule: provider가 있으면 비중 검사, 없으면 ALLOW
```

## 3. 추가/수정 클래스 목록

| 파일 | 작업 |
|------|------|
| `RiskContext.java` | positionCount, baselineVolatility, concentrationProvider 필드 추가 |
| `DailyLossLimitPctRule.java` | **신규** |
| `VolatilitySpikeRelativeRule.java` | **신규** |
| `MaxPositionCountRule.java` | **신규** |
| `ConcentrationLimitRule.java` | **신규** (확장 포인트) |
| `ConcentrationProvider.java` | **신규** 인터페이스 |
| `RiskConfig.java` | **신규** 플루언트 빌더 |
| `RiskConfigDto.java` | maxPositionCount, dailyLossLimitPct, volatilitySpikeMultiplier 등 필드 추가 |
| `RiskEngineBuilder.java` | RiskConfigDto 매핑 확장 |
| `RiskEngine.java` | enrichContext에 baselineVolatility, positionCount 반영 |
| `BacktestEngine.java` | buildRiskContext에 positionCount 전달 |

## 4. 설정 예시

### 4.1 RiskConfig 플루언트 빌더

```java
RiskEngine engine = RiskConfig.builder()
    .dailyLossLimit(200_000)
    .dailyLossLimitPct(2.0)             // 2% 일손실 한도
    .consecutiveLossLimit(3)
    .portfolioMddLimitPct(15.0, true)   // MDD 15% 초과 시 FORCE_EXIT
    .circuitBreaker(5.0, 20.0)          // 일손실 5% 또는 MDD 20% 시 서킷브레이커
    .volatilitySpikeRelative(2.0)       // vol > baseline*2 시 진입 차단
    .maxPositionCount(5)
    .concentrationLimit(25.0, 50.0)     // 종목 25%, 섹터 50% 한도
    .regimeFilter(20, 0.025)
    .volatilityLookback(20)
    .buildEngine();
```

### 4.2 직접 addRule 조합

```java
RiskEngine engine = new RiskEngine()
    .addRule(new DailyLossLimitRule(200_000))
    .addRule(new DailyLossLimitPctRule(2.0))
    .addRule(new ConsecutiveLossLimitRule(3))
    .addRule(new PortfolioMddLimitRule(15.0, true))
    .addRule(new CircuitBreakerRule(5.0, 20.0))
    .addRule(new VolatilitySpikeRelativeRule(2.0))
    .addRule(new MaxPositionCountRule(5))
    .regimeFilter(RegimeFilter.simple(20, 0.025))
    .volatilityLookback(20);
```

### 4.3 RiskConfigDto (API) 예시

```json
{
  "dailyLossLimit": 200000,
  "dailyLossLimitPct": 2.0,
  "consecutiveLossLimit": 3,
  "portfolioMddLimitPct": 15.0,
  "portfolioMddForceExit": true,
  "circuitBreakerDailyLossPct": 5.0,
  "circuitBreakerMddPct": 20.0,
  "volatilitySpikeMultiplier": 2.0,
  "maxPositionCount": 5,
  "maxSymbolWeightPct": 25.0,
  "maxSectorWeightPct": 50.0,
  "volatilityLookback": 20
}
```
