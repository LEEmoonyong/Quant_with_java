# StrategyOptimizer 설계 문서

## 개요

전략 파라미터 최적화를 위한 통합 구조. `ParameterEvaluationEngine` + `StrategyOptimizer` 기반.
Optimization / Walk-Forward 모두 동일한 평가·목표 함수를 사용한다.

## 아키텍처

```
ParameterEvaluationEngine  ← 단일 후보 평가 (train/test 분할)
         ↑
StrategyOptimizer         ← 후보 생성, 병렬 평가, 상위 N개
         ↑
   Optimization / WalkForward API
```

## 핵심 클래스

### ParameterEvaluationEngine

단일 파라미터 조합 평가. train/test 분할, walk-forward period 평가에 사용.

- `evaluate(strategyType, params, bars, trainRange, testRange)` → EvaluationResult
- config, strategyCreator, OptimizationObjective 주입
- 예외 시 EvaluationResult.failure(params, error) 반환 (null 대신)

### EvaluationResult

- `params`, `trainMetrics`, `testMetrics`, `trainScore`, `testScore`, `error`
- `isSuccess()`: error == null

### OptimizationObjective

Sharpe, MDD, Profit Factor, Trade Count 가중합. 기본값: defaults().

| 지표 | 기본 가중치 |
|------|-------------|
| Sharpe | 1.0 |
| MDD | 0.5 |
| Profit Factor | 0.3 |
| Trade Count | 0.1 |
| minTrades | 5 |

### StrategyOptimizer

- Grid Search / Random Search (ParamSpace 기반)
- ParamGrid만 있으면 Random 시 grid 조합에서 무작위 샘플링
- `run(strategyType, paramSpace, bars)` - trainRatio로 split
- `run(strategyType, paramSpace, bars, trainRange, testRange)` - 명시적 구간 (Walk-Forward용)
- 병렬 실행, 상위 N개 반환
- 실패한 후보는 결과에서 제외

### ParamSpace

- `generateGrid()`: ParamGrid + 제약 조건
- `generateRandom(n)`: dimensions 또는 ParamGrid 조합에서 무작위 샘플

## Walk-Forward 연동

`WalkForwardRunner`가 구간별로 `StrategyOptimizer.run(..., trainRange, valRange)`를 호출.
동일한 objective, searchType, topN 사용. ParamSpace 제약/랜덤 탐색 지원.

## API

- `POST /api/optimization`: searchType, randomTrials, topN, trainRatio, paramGrid
- `POST /api/walkforward`: searchType, randomTrials, topN (구간별 최적화 옵션)

## 확장 포인트

- indicator cache / 전처리 컨텍스트 재사용
- purged split, embargo (bias prevention)
- nested walk-forward
