# 백테스트 결과 화면 개선안

## 1. 화면 구조 개선안

### 현재 구조
- **BacktestPage**: 설정 → 실행 → MetricsCard + EquityChart 인라인 표시
- **ComparePage**: 비교 실행 → 전략별 MetricsCard 인라인 표시
- **BacktestResultPage**: react-router 기반 별도 페이지 (App에 미연동)

### 목표 구조
```
BacktestPage
├── 설정 영역 (전략, 파라미터, 봉 개수 등)
├── 실행 버튼 / 비동기 진행바
└── 결과 분석 영역 (result 있을 때)
    ├── 성과 요약 (MetricsCard)
    ├── 확장 지표 (ExtendedMetricsCard) ✓ 구현됨
    ├── 자산곡선 + 드로우다운 (2열 그리드) ✓ 구현됨
    └── 월별 수익률 Heatmap ✓ 구현됨
```

### 컴포넌트 분리 제안

| 컴포넌트 | 역할 | 재사용 |
|----------|------|--------|
| MetricsCard | 기본 지표 (수익률, 승률, MDD, 샤프, 거래수) | BacktestPage, ComparePage |
| ExtendedMetricsCard | 확장 지표 (CAGR, Sortino, Calmar 등) | BacktestPage |
| EquityChart | 자산곡선 (recharts) | BacktestPage |
| DrawdownChart | 드로우다운 곡선 | BacktestPage |
| MonthlyReturnHeatmap | 월별 수익률 히트맵 | BacktestPage |
| ResultAnalysisSection | 위 분석 컴포넌트를 묶는 래퍼 | BacktestPage → ComparePage 공유 가능 |

### 상태 관리 방식 제안

- **현재**: 페이지별 `useState`로 result, loading, error 관리
- **권장**: 분석 UI 전용 상태는 페이지 내 로컬 유지. 추후 실험 비교·저장 시:
  - **Context** 또는 **Zustand**: 여러 실험 결과 캐시, 파라미터 저장
  - **URL search params**: 결과 ID 공유/북마크

---

## 2. 구현된 기능 (API 변경 없이)

| 기능 | 상태 | 비고 |
|------|------|------|
| Drawdown curve | ✓ | equityCurve에서 계산 |
| 월별 수익률 heatmap | ✓ | extendedMetrics.monthlyReturns |
| 확장 지표 (CAGR, Sortino, Calmar 등) | ✓ | ExtendedMetricsCard |
| 자산곡선 + 드로우다운 2열 배치 | ✓ | 반응형 그리드 |

---

## 3. API 확장 후 구현 가능 기능

| 기능 | 필요 API | 설명 |
|------|----------|------|
| 거래 내역 테이블 | `trades: TradeDto[]` | 진입/청산 시점, 보유기간, 손익, 수수료 |
| 거래별 진입/청산 시점 | `trades[].entryTime, exitTime` | - |
| 거래별 보유기간 | `trades[].holdingDays` 또는 계산 | - |
| 거래별 손익·수수료 | `trades[].pnl, entryFee, exitFee` | - |

### BacktestResponseDto 확장 예시

```java
public record TradeDto(
    String symbol,           // 종목
    String side,             // LONG | SHORT
    LocalDateTime entryTime,
    LocalDateTime exitTime,
    double entryPrice,
    double exitPrice,
    double pnl,
    double pnlPct,
    double entryFee,
    double exitFee,
    int holdingBars
) {}

// BacktestResponseDto에 추가
List<TradeDto> trades;
```

---

## 4. 벤치마크 대비 비교

- **BenchmarkPage**: `analyzeBenchmark` API로 전략 vs 벤치마크 분석 제공
- **BacktestPage**: 단일 백테스트만 수행 → 벤치마크 비교 없음
- **제안**: BacktestPage에 “벤치마크 추가” 옵션을 두고, `BenchmarkAnalyzeRequestDto`로 분석 후 결과 화면에 α, β, 초과수익 등 표시

---

## 5. 여러 실험 결과 비교 테이블

- **목적**: 파라미터 변형, 전략 변경 등 여러 실험을 저장 후 한 화면에서 비교
- **필요**: 실험 저장소(메모리/로컬스토리지), 테이블 컴포넌트(정렬/필터)
- **데이터 형식**:
  ```ts
  interface SavedExperiment {
    id: string;
    name: string;
    params: Record<string, unknown>;
    result: BacktestResponseDto;
    createdAt: string;
  }
  ```

---

## 6. 정렬/필터 기능

- **대상**: 거래 테이블(API 확장 후), 실험 비교 테이블
- **기능**: 컬럼별 정렬, 손익/승패 필터, 기간 필터

---

## 7. 파라미터 저장/불러오기 확장 포인트

```ts
// 확장 포인트: useParamPreset.ts
interface ParamPreset {
  id: string;
  name: string;
  strategyType: string;
  params: Record<string, number>;
  config?: BacktestConfigDto;
}

// localStorage 또는 API로 저장/불러오기
function savePreset(preset: ParamPreset): void;
function loadPresets(): ParamPreset[];
```

---

## 8. 추후 추가 기능 제안

1. **차트 라이브러리 통일**: EquityChart 등은 recharts, MddChart 등은 chart.js → recharts로 통일 고려
2. **BacktestResultPage App 연동**: 탭 또는 라우트로 결과 전용 페이지 노출
3. **ComparePage 개선**: compare API가 full BacktestResponseDto를 반환하도록 확장 시, 전략별 자산곡선/드로우다운 표시
4. **CSV 내보내기**: 거래 테이블, 월별 수익률 등 분석 데이터 다운로드
5. **인쇄/PDF 리포트**: 현재 txt 리포트 외 HTML/PDF 출력
