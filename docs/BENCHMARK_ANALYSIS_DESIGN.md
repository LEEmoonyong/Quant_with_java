# 벤치마크 대비 성과 분석 설계

## 개요

전략 성과를 벤치마크 대비로 분석하는 `BenchmarkAnalyzer` 및 `ComparativePerformanceReport` 구조.

## 기능

1. **Benchmark equity curve 비교** - 전략/벤치마크 자산곡선 병렬 보유
2. **Alpha / Beta** - 벤치마크 회귀 기반
3. **Excess Return** - 전략 수익률 - 벤치마크 수익률
4. **Tracking Error** - 초과수익률의 연율화 표준편차
5. **Information Ratio** - (전략 - 벤치마크) / Tracking Error
6. **Benchmark drawdown 비교** - 전략 MDD vs 벤치마크 MDD
7. **차트 데이터** - Strategy vs Benchmark 누적수익률·MDD 시계열

## 클래스 구조

```
backtest.engine.report/
├── ComparativeMetrics      # alpha, beta, excessReturn, TE, IR, strategyMdd, benchmarkMdd
├── ChartDataPoint          # (timestamp, strategyCumPct, benchmarkCumPct, strategyDd, benchmarkDd)
├── ComparativePerformanceReport  # 전체 비교 리포트
└── BenchmarkAnalyzer       # 분석 실행
```

## 사용법

### 1. BacktestResult + 벤치마크 수익률

```java
BacktestResult result = engine.run(strategy, bars);
List<Double> benchmarkReturns = ...;  // period returns, bars와 동일 구간

ComparativePerformanceReport report = BenchmarkAnalyzer.analyze(result, benchmarkReturns);
```

### 2. BacktestResult + 벤치마크 자산곡선

```java
List<Double> benchmarkEquityCurve = ...;  // length = strategy equity length
ComparativePerformanceReport report = BenchmarkAnalyzer.analyze(result, benchmarkEquityCurve);
```

### 3. 차트 데이터 활용

```java
for (ChartDataPoint p : report.chartData()) {
    // p.timestamp(), p.strategyCumulativeReturnPct(), p.benchmarkCumulativeReturnPct()
    // p.strategyDrawdownPct(), p.benchmarkDrawdownPct()
}
```

### 4. 리포트 출력

```java
ReportGenerator gen = new ReportGenerator();
System.out.println(gen.generateComparative(report));
```

## 지표 정의

| 지표 | 정의 |
|------|------|
| Alpha | 전략 연수익 - β × 벤치마크 연수익 |
| Beta | cov(strategy, benchmark) / var(benchmark) |
| Excess Return | 전략 총수익률 - 벤치마크 총수익률 |
| Tracking Error | std(strategy - benchmark) × √252 |
| Information Ratio | (전략 연수익 - 벤치마크 연수익) / Tracking Error |
