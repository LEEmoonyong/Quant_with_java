# 기관형 성과 리포트 설계

## 개요

PerformanceMetrics를 기관 수준으로 확장하고 ReportGenerator를 통해 리포트 출력.

## 클래스 구조

```
backtest.engine.report/
├── InstitutionalMetrics    # 확장 지표 (CAGR, Calmar, Sortino 등)
├── ReturnBreakdown         # 월별/연별 수익률 테이블
├── BenchmarkMetrics        # 벤치마크 대비 (Alpha, Beta, IR)
├── PerformanceReport       # 리포트 집합
├── MetricsCalculator       # 계산 로직
└── ReportGenerator         # 텍스트/마크다운 포맷팅
```

## 지표 목록

| 지표 | 설명 | 산출 |
|------|------|------|
| **CAGR** | 연평균 복리 수익률 | (최종/초기)^(1/years)-1 |
| **Calmar Ratio** | CAGR / MDD | |
| **Sortino Ratio** | 하방편차 기반 위험 조정 수익률 | mean / downsideStd * √252 |
| **Expectancy** | 거래당 기대 수익 | winRate*avgWin - (1-winRate)*avgLoss |
| **Average Win** | 승리 거래 평균 수익 | |
| **Average Loss** | 손실 거래 평균 손실 (양수) | |
| **Payoff Ratio** | Avg Win / Avg Loss | |
| **Recovery Factor** | 순이익 / MDD | |
| **Exposure** | 포지션 보유 비율 | holdingDays / totalDays |
| **Avg Holding Period** | 평균 보유 일수 | |
| **Turnover** | 거래대금 / 평균 자산 | |
| **Monthly Return Table** | 월별 수익률 | |
| **Yearly Return Breakdown** | 연도별 수익률 | |
| **Alpha** | 벤치마크 대비 초과 수익 | |
| **Beta** | 벤치마크 대비 민감도 | |
| **Information Ratio** | 추적오차 대비 초과 수익 | |

## 사용 흐름

### 1. 백테스트 후 리포트 생성

```java
BacktestEngine engine = new BacktestEngine(config);
BacktestResult result = engine.run(strategy, bars);

// BacktestResult에 bars 자동 포함
PerformanceReport report = MetricsCalculator.fromResult(result);
ReportGenerator gen = new ReportGenerator();
System.out.println(gen.generate(report));
System.out.println(gen.generateMarkdown(report));
```

### 2. 벤치마크 대비

```java
List<Double> benchmarkReturns = ...;  // bars 수와 동일한 일수익률
PerformanceReport report = MetricsCalculator.fromResult(result, null, benchmarkReturns);
report.benchmark().ifPresent(b -> 
    System.out.println("Alpha: " + b.alpha() + ", Beta: " + b.beta()));
```

### 3. ReportGenerator에서 BacktestResult 직접 사용

```java
ReportGenerator gen = new ReportGenerator();
System.out.println(gen.generate(result));
```

## BacktestResult 변경

- `bars`: 엔진이 실제 사용한 봉 구간 저장 (equityCurve와 1:1 대응)
- `bars()`: Optional로 조회

## PerformanceMetrics와의 관계

- `PerformanceMetrics`는 기존대로 유지 (하위 호환)
- `InstitutionalMetrics`는 `PerformanceMetrics core`를 포함
- `MetricsCalculator`가 둘 다 생성
