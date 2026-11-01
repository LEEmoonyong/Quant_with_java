# 리스크 관리 엔진 설계

## 개요

독립적인 리스크 관리 엔진. RiskRule 조합으로 진입 차단, 강제 청산, 서킷 브레이커 지원.

## 지원 기능

| 기능 | Rule | 설명 |
|------|------|------|
| 1. 종목당 최대 손실 | PerSymbolLossLimitRule | symbolPnL < -limit 시 BLOCK_ENTRY |
| 2. 일일 최대 손실 | DailyLossLimitRule | dailyPnL < -limit 시 BLOCK_ENTRY |
| 3. 연속 손실 제한 | ConsecutiveLossLimitRule | consecutiveLosses >= N 시 BLOCK_ENTRY |
| 4. 변동성 급증 | VolatilitySpikeRule | vol > threshold 시 BLOCK_ENTRY |
| 5. 시장 레짐 필터 | RegimeFilterRule | blockedRegimes에서 BLOCK_ENTRY |
| 6. 포트폴리오 MDD | PortfolioMddLimitRule | mdd > limit 시 BLOCK_ENTRY 또는 FORCE_EXIT |
| 7. 서킷 브레이커 | CircuitBreakerRule | 일일/MDD 임계 초과 시 CIRCUIT_BREAKER |

## 클래스 구조

```
backtest.engine.risk/
├── RiskContext        # 리스크 평가용 컨텍스트
├── RiskRule           # 규칙 인터페이스
├── RiskDecision       # ALLOW, BLOCK_ENTRY, FORCE_EXIT, CIRCUIT_BREAKER
├── MarketRegime       # BULL, BEAR, SIDEWAYS, HIGH_VOLATILITY
├── RegimeFilter       # 시장 레짐 판별
├── PerSymbolLossLimitRule
├── DailyLossLimitRule
├── ConsecutiveLossLimitRule
├── VolatilitySpikeRule
├── RegimeFilterRule
├── PortfolioMddLimitRule
├── CircuitBreakerRule
└── RiskEngine         # 규칙 집합 평가
```

## BacktestEngine 연동

```java
RiskEngine riskEngine = new RiskEngine()
    .addRule(new DailyLossLimitRule(200_000))
    .addRule(new CircuitBreakerRule(5.0, 20.0))
    .regimeFilter(RegimeFilter.simple(20, 0.025));

BacktestEngine engine = new BacktestEngine(config);
BacktestResult result = engine.run(strategy, bars, indicatorService, range, barMetadata, riskEngine);
```

- **allowEntry**: 신규 진입 전 호출, false면 진입 스킵
- **shouldForceExit**: 포지션 보유 시 호출, true면 강제 청산
- **isCircuitBreakerTripped**: true면 전체 진입 차단
