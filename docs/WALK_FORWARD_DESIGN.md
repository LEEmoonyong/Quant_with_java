# Walk-Forward 검증 설계

## 1. 개요

인샘플(학습) / 아웃오브샘플(검증) 분리 후, 롤링 또는 익스팬딩 윈도우로 반복 검증.
`StrategyOptimizer`를 사용해 구간별 최적화를 수행하며, Optimization과 동일한 objective·candidate 규칙 적용.

## 2. 아키텍처

```
WalkForwardRunner
    ├── WalkForwardConfig (윈도우/구간 설정)
    ├── WalkForwardOptimizationOptions (searchType, randomTrials, topN, objective)
    └── StrategyOptimizer (구간별 호출)
            └── ParameterEvaluationEngine
```

- **단일 백테스트 엔진**: BacktestEngine
- **공통 최적화 계층**: ParameterEvaluationEngine, StrategyOptimizer
- **통합 objective**: OptimizationObjective.defaults() (Sharpe+MDD+PF+TradeCount)

## 3. 클래스 구조

```
walkforward/
├── ParameterSet.java
├── ParamGrid.java
├── OptimizationResult.java
├── ValidationResult.java      # validationScore 추가
├── WalkForwardPeriod.java
├── WalkForwardConfig.java
├── WalkForwardOptimizationOptions.java  # 신규
├── WalkForwardReport.java     # averageValidationScore 추가
└── WalkForwardRunner.java     # StrategyOptimizer 사용
```

## 4. 흐름

1. WalkForwardConfig로 구간 생성 (rolling / expanding)
2. 각 구간마다: StrategyOptimizer.run(strategyType, paramSpace, bars, trainRange, valRange)
3. 상위 1개(또는 topN) 선택 → OptimizationResult, ValidationResult 저장
4. WalkForwardReport로 구간별·전체 요약

## 5. 윈도우 타입

- **ROLLING**: 고정 크기 학습 창이 시점을 따라 이동
- **EXPANDING**: 학습 창이 점점 커지고, 검증 구간만 이동

## 6. 최적화 옵션

| 옵션 | 기본값 | 설명 |
|------|--------|------|
| searchType | GRID | GRID / RANDOM |
| randomTrials | 100 | RANDOM 시 시도 수 |
| topN | 1 | 구간별 상위 N개 중 1개 선택 |
| objective | defaults() | OptimizationObjective |

## 7. API

**요청 (WalkForwardRequestDto)**
- strategyType, bars, config, windowType, trainSize, validationSize, stepSize
- paramGrid, params (BUILDER용)
- **searchType**, **randomTrials**, **topN** (신규)

**응답 (WalkForwardResponseDto)**
- strategyType, periods
- **averageValidationReturn, averageValidationSharpe, averageValidationMaxDrawdown**
- **averageValidationScore** (composite)
- **totalValidationTrades**

**구간 (WalkForwardPeriodDto)**
- periodIndex, train, validation
- **bestParams** (Map), **trainScore**, **validationScore**, **bestParamsStr** (하위 호환)

## 8. 사용 예

```java
WalkForwardConfig wfConfig = WalkForwardConfig.builder()
    .rolling().trainSize(252).validationSize(63).stepSize(63).build();

WalkForwardOptimizationOptions optOpts = WalkForwardOptimizationOptions.builder()
    .searchType(StrategyOptimizer.SearchType.RANDOM)
    .randomTrials(50).topN(1).build();

WalkForwardRunner runner = new WalkForwardRunner(config, wfConfig, StrategyFactory::create)
    .optimizationOptions(optOpts);

WalkForwardReport report = runner.run("MA_CROSSOVER", paramGrid, bars);
```

## 9. 확장 포인트

- purged split / embargo (look-ahead bias 방지)
- nested walk-forward
- period별 top candidates 보존
