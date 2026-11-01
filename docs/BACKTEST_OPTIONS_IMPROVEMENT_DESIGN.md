# 단일 백테스트 6개 옵션 정교화 설계

## 개요

단일 백테스트 화면의 6개 기능(비동기 실행, 이벤트 기반 엔진, 디버그 로그, 리스크 관리, 레짐 필터, CSV 데이터)을 체크박스 수준에서 신뢰할 수 있는 실전 백테스팅 기능으로 업그레이드하기 위한 설계 문서이다.

---

## 1. 현재 구조 문제점

### 1.1 비동기 실행
- **Job 상태**: PENDING, RUNNING, COMPLETED, FAILED만 존재. CANCELED 없음.
- **Job 저장소**: InMemoryJobRepository(기본) / FileJobRepository(옵션). 서버 재시작 시 InMemory job 유실.
- **EventDriven 비동기 미지원**: `BacktestJobService.runBacktestAsync`는 `runBacktest`만 호출. 이벤트 기반 엔진+디버그 로그 조합 불가.
- **진행률**: 단일 백테스트는 10→100 점프. Compare만 전략별 progress 계산.
- **취소 API**: PATCH /jobs/{id}/cancel 미구현.
- **Timeout/stale job 정리**: 미구현.
- **에러 추적**: `buildErrorLog`로 stack trace 문자열화. 구조화된 실패 원인 없음.

### 1.2 이벤트 기반 엔진
- **리스크 미지원**: `EventDrivenBacktestEngine`에 RiskEngine 주입 경로 없음.
- **엔진 이중화**: BacktestEngine과 EventDrivenBacktestEngine이 별도 구현. 수수료/슬리피지/마진 등 공통 로직 중복 가능.
- **이벤트 타입**: 14종 존재하나 RISK_BLOCKED, REGIME_CHANGED 등 명시적 타입 없음.
- **이벤트 순서/라이프사이클**: 코드 내 암묵적 순서에 의존. 문서화 부족.

### 1.3 디버그 로그
- **사용 범위**: EventDriven 전용. 일반 BacktestEngine에서는 로그 불가.
- **로그 스키마**: `BacktestDebugLog`가 signalLogs, decisionTraces 등 리스트 구조. correlationId, logLevel, timestamp 일관성 부족.
- **파일 크기**: 제한/샘플링/압축 없음. 대용량 시 메모리/응답 비용 큼.

### 1.4 리스크 관리
- **regimeFilter 강제**: `RiskEngineBuilder`가 항상 `RegimeFilter.simple(lookback, volThresh)` 설정. DTO에 regime 관련 없어도 강제 적용.
- **규칙 모듈화**: RiskRule 인터페이스는 있으나, 규칙별 severity, suggestedAction 등 구조화된 결과 없음.
- **차단 이력**: `lastDecision`만 저장. 어떤 규칙이 언제 발동했는지 히스토리 없음.
- **EventDriven 통합**: RiskEngine 연동 경로 없음.

### 1.5 레짐 필터
- **benchmark/breadth 미지원**: RegimeConfigDto에 useBenchmark, useBreadth 없음. CompositeRegimeDetector.builder()에서 false 고정.
- **hysteresis/persistence 없음**: 레짐 전환 시 딜레이 없이 즉시 전환. 잦은 흔들림 가능.
- **레짐 변경 이력**: 결과에 regime history 없음.

### 1.6 CSV 데이터
- **검증 부족**: 프론트 `parseCsvBars`는 NaN, 6열 체크만. OHLC 관계(high>=low 등), 정렬, 중복, 음수 차단 없음.
- **백엔드 검증**: `toBars`에서 추가 검증 없음.
- **에러 메시지**: "몇 번째 줄에서 무엇이 잘못됐는지" 제공 안 함.

### 1.7 기능 간 정합성
- **비동기 vs 이벤트 기반**: 비동기가 runBacktest만 호출하므로 이벤트 기반+비동기 조합 불가. 구조적 제약.
- **이벤트 기반 vs 리스크**: EventDriven에 RiskEngine 주입 경로 없음. 엔진 설계상 분리.
- **디버그 로그 vs 일반 엔진**: BacktestEngine은 EventBus 미사용 → 로그 수집 불가.
- **프론트**: 체크박스 disable만 있고, "왜 함께 못 쓰는지" 설명 없음.

---

## 2. 기능별 개선 설계

### 2.1 [1] 비동기 실행 개선

#### 목표
- 명확한 Job state machine (QUEUED→RUNNING→COMPLETED/FAILED/CANCELED)
- JobStore 인터페이스 분리, InMemoryJobStore + 확장용 PersistentJobStore
- 취소 API, timeout, stale job 정리
- EventDriven+디버그 비동기 지원
- 구조화된 에러 응답

#### 설계
- **JobState**: `QUEUED, RUNNING, COMPLETED, FAILED, CANCELED`
- **JobMetadata 확장**: `stage: String`, `startedAt`, `finishedAt`, `errorCode`, `errorMessage`, `errorDetails`
- **JobStore 인터페이스**: `save`, `findById`, `update`, `delete`, `listStale(Instant before)` (stale 정리용)
- **BacktestJobService**:
  - `submitBacktest(request, options)` → options에 `useEventDriven`, `includeDebugLog` 포함
  - `runBacktestAsync` 분기: `useEventDriven`이면 `runEventDrivenBacktest` 호출
  - `@Async`에 timeout 설정 (예: 10분)
  - `cancel(jobId)` 구현: RUNNING이면 `InterruptibleTask` 체크 또는 다음 safe point에서 중단
- **결과 구조화**: `JobResultDto`에 `appliedOptions`, `validationSummary` 등 포함

---

### 2.2 [2] 이벤트 기반 엔진 개선

#### 목표
- 이벤트 타입 명확화
- 주문/체결/포지션 lifecycle 문서화
- RiskEngine 연동 경로 확보 (pre-trade risk check)
- 일반 엔진과 공통 레이어 재사용

#### 설계
- **추가 이벤트 타입**: `OnRiskBlockedEvent`, `OnRegimeChangedEvent`
- **Event 순서 문서화**: `docs/EVENT_FLOW.md` 생성. BAR→SIGNAL→DECISION→ORDER_SUBMITTED→ORDER_FILLED 순 고정.
- **EventDrivenBacktestEngine**:
  - `RiskEngine`(선택) 주입. 진입 직전 `allowEntry` 호출. false 시 `OnRiskBlockedEvent` 발행 후 진입 생략.
  - `shouldForceExit` 호출 시 청산 → `OnOrderSubmittedEvent` 등 기존 흐름 사용.
- **공통 레이어**: 수수료/슬리피지/마진 계산을 `ExecutionCostCalculator` 등으로 분리. 두 엔진에서 공유.

---

### 2.3 [3] 디버그 로그 개선

#### 목표
- JSON 스키마 명확화
- 로그 레벨, correlationId 지원
- 일반 엔진에서도 핵심 의사결정 로그 가능
- 다운로드용 raw + 화면용 condensed

#### 설계
- **DebugLogEntry** (공통):
  - `timestamp`, `barIndex`, `symbol`, `strategyName`, `logType`, `eventType`
  - `decision`, `reason`, `ruleMatched`, `indicatorValues`
  - `orderId`, `positionId`, `correlationId`
  - `level`: INFO, DEBUG, WARN, ERROR
- **일반 엔진 로그**: BacktestEngine에 `DebugLogSink`(인터페이스) 주입. 신호/진입/청산 등 핵심 시점에 sink.write(entry) 호출. EventBus 불필요.
- **크기 제한**: `maxDebugEntries`(예: 10000). 초과 시 샘플링 또는 잘림 + `truncated: true` 표시.

---

### 2.4 [4] 리스크 관리 개선

#### 목표
- RiskRule 인터페이스 기반 모듈화 유지
- RiskEvaluationResult 구조화
- regimeFilter 강제 해제 (선택적)
- 차단 이력 기록

#### 설계
- **RiskEvaluationResult**: `allowed`, `blockedReason`, `triggeredRule`, `severity`, `suggestedAction`
- **RiskEngine.evaluate()**: List<RiskEvaluationResult> 반환. allowEntry는 하나라도 BLOCK이면 false.
- **RiskEventLog**: 차단 발생 시 `RiskEventLog` 기록. 디버그 로그/결과 요약에 포함.
- **RegimeFilter**: DTO에 `regimeFilterEnabled` 등 추가. false면 engine.regimeFilter(null) 허용.

---

### 2.5 [5] 레짐 필터 개선

#### 목표
- hysteresis, minimum persistence, confirmation bars
- 레짐 변경 이력 기록
- RegimeConfigDto에 useBenchmark, useBreadth 추가

#### 설계
- **CompositeRegimeDetector 확장**: `hysteresisBars`, `minPersistenceBars`, `confirmationBars` 파라미터
- **RegimeHistory**: List<{barIndex, fromRegime, toRegime, reason}>
- **RegimeConfigDto**: `useBenchmark`, `useBreadth`, `hysteresisBars`, `minPersistenceBars` 추가
- **포지션 정책**: `onRegimeChange`: HOLD, CLOSE_ALL, NO_NEW_ENTRY 등 선택 (추후)

---

### 2.6 [6] CSV 데이터 입력 개선

#### 목표
- Parser와 Validator 분리
- OHLC 관계, 정렬, 중복, 음수 검증
- 줄 단위 에러 메시지

#### 설계
- **CsvBarValidator**: `validate(lines) -> ValidationResult`
  - ValidationResult: `valid`, `errors: List<{line, column, code, message}>`, `summary`
- **검증 항목**: 필수 컬럼, timestamp 파싱, OHLC (high>=low, open/close in [low,high]), 음수 가격/거래량, 정렬, 중복
- **CsvBarParser**: validator 통과 후 파싱. 실패 시 ValidationResult 반환.
- **API**: `/api/bars/validate` (선택) 또는 request 시 bars와 함께 validationSummary 반환.

---

## 3. 공통 인터페이스/데이터 구조 제안

### 3.1 옵션 DTO (요청)

```java
// BacktestRequestDto 확장 또는 별도 wrapper
public record AsyncOptions(
    boolean enabled,
    Integer timeoutSeconds
) {}

public record EventDrivenOptions(
    boolean enabled
) {}

public record DebugLogOptions(
    boolean enabled,
    Integer maxEntries,
    boolean includeCondensedSummary
) {}

public record RiskOptions(
    boolean enabled,
    RiskConfigDto config
) {}

public record RegimeOptions(
    boolean enabled,
    RegimeConfigDto config
) {}

public record CsvInputOptions(
    boolean useCsv,
    String rawCsv,
    List<BarDto> parsedBars  // 또는 validationResult
) {}

public record BacktestRunOptions(
    AsyncOptions async,
    EventDrivenOptions eventDriven,
    DebugLogOptions debugLog,
    RiskOptions risk,
    RegimeOptions regime,
    CsvInputOptions csvInput
) {}
```

### 3.2 결과 DTO (응답)

```java
public record AppliedOptions(
    boolean async,
    boolean eventDriven,
    boolean debugLog,
    boolean risk,
    boolean regime,
    String dataSource  // "sample" | "csv"
) {}

public record ValidationSummary(
    boolean valid,
    int totalRows,
    int parsedRows,
    List<ValidationError> errors,
    String message
) {}

public record RiskSummary(
    int blockCount,
    int forceExitCount,
    List<String> triggeredRules
) {}

public record RegimeSummary(
    int regimeChangeCount,
    Map<String, Integer> regimeDistribution
) {}

public record DebugSummary(
    int totalEntries,
    boolean truncated,
    Map<String, Integer> eventTypeCounts
) {}

public record BacktestResponseDto(
    // 기존 필드
    String strategyName,
    double totalReturn,
    ...
    // 신규
    AppliedOptions appliedOptions,
    ValidationSummary validationSummary,
    RiskSummary riskSummary,
    RegimeSummary regimeSummary,
    DebugSummary debugSummary,
    Map<String, Object> debugLog  // optional
) {}
```

---

## 4. 추가/수정 클래스 목록

### 신규 클래스
| 클래스 | 패키지 | 역할 |
|--------|--------|------|
| `JobStore` | backtest.api.job | Job 저장소 인터페이스 |
| `InMemoryJobStore` | backtest.api.job | 기존 InMemoryJobRepository 대체 또는 래핑 |
| `RiskEvaluationResult` | backtest.engine.risk | 규칙 평가 결과 |
| `RiskEventLog` | backtest.engine.risk | 차단 이력 |
| `DebugLogSink` | backtest.engine.log | 일반 엔진용 로그 싱크 |
| `DebugLogEntry` | backtest.engine.log | 통합 로그 엔트리 |
| `CsvBarValidator` | backtest.api.validation | CSV 검증 |
| `ValidationResult` | backtest.api.validation | 검증 결과 |
| `RegimeHistory` | backtest.engine.regime | 레짐 변경 이력 |
| `AppliedOptions` | backtest.api.dto | 적용된 옵션 |
| `ValidationSummary` | backtest.api.dto | 검증 요약 |
| `RiskSummary` | backtest.api.dto | 리스크 요약 |
| `RegimeSummary` | backtest.api.dto | 레짐 요약 |
| `DebugSummary` | backtest.api.dto | 디버그 요약 |

### 수정 클래스
| 클래스 | 변경 내용 |
|--------|-----------|
| `JobMetadata` | stage, startedAt, finishedAt, errorCode, errorMessage |
| `BacktestJobService` | EventDriven 비동기 지원, cancel, timeout |
| `EventDrivenBacktestEngine` | RiskEngine 주입, OnRiskBlockedEvent |
| `BacktestEngine` | DebugLogSink 주입 (선택) |
| `RiskEngine` | evaluate() 반환 타입, RiskEvaluationResult |
| `RiskEngineBuilder` | regimeFilter 선택적 |
| `CompositeRegimeDetector` | hysteresis, persistence 파라미터 |
| `RegimeConfigDto` | useBenchmark, useBreadth, hysteresisBars |
| `BacktestResponseDto` | appliedOptions, *Summary 필드 |
| `parseCsvBars` (frontend) | validator 호출, ValidationResult 반환 |
| `BarDto` / `toBars` | 백엔드 validation 적용 |

---

## 5. 수정 파일 목록

### 백엔드
- `src/backtest/api/job/JobRepository.java` → JobStore 인터페이스 정리
- `src/backtest/api/job/JobMetadata.java`
- `src/backtest/api/job/BacktestJobService.java`
- `src/backtest/api/controller/JobStatusController.java` (cancel API)
- `src/backtest/api/dto/BacktestRequestDto.java`
- `src/backtest/api/dto/BacktestResponseDto.java`
- `src/backtest/api/dto/EventDrivenBacktestResponseDto.java`
- `src/backtest/api/service/BacktestApiService.java`
- `src/backtest/engine/EventDrivenBacktestEngine.java`
- `src/backtest/engine/BacktestEngine.java`
- `src/backtest/engine/risk/RiskEngine.java`
- `src/backtest/engine/risk/RiskRule.java`
- `src/backtest/api/service/RiskEngineBuilder.java`
- `src/backtest/engine/regime/CompositeRegimeDetector.java`
- `src/backtest/api/dto/RegimeConfigDto.java`
- `src/backtest/engine/log/BacktestLogCollector.java`
- `frontend/src/utils/csvBars.ts`
- `frontend/src/types.ts`
- `frontend/src/pages/BacktestPage.tsx`

---

## 6. 프론트 변경 사항

1. **옵션 객체화**: 체크박스 → `AsyncOptions`, `DebugLogOptions` 등 구조체와 매핑.
2. **호환성 표시**: "비동기 실행 시 이벤트 기반 엔진 사용 가능" 등 툴팁/도움말. 불가 조합은 disabled + 이유 표시.
3. **결과 요약**: AppliedOptions, ValidationSummary, RiskSummary, RegimeSummary, DebugSummary 표시 영역.
4. **CSV 검증**: 붙여넣기 후 "검증" 버튼 또는 자동 검증. 에러 목록 표시.
5. **Job 실패**: errorCode, errorMessage 구조화 표시.

---

## 7. 기능 간 호환성 정책

| 조합 | 지원 | 비고 |
|------|------|------|
| 비동기 + 일반 엔진 | O | 현재 동작 |
| 비동기 + 이벤트 기반 | O | 구조 개선 후 지원 |
| 비동기 + 디버그 로그 | O | 이벤트 기반과 함께 |
| 이벤트 기반 + 리스크 | O | pre-trade risk check 추가 후 |
| 이벤트 기반 + 디버그 | O | 현재 지원 |
| 일반 엔진 + 디버그 | O | DebugLogSink 추가 후 |
| 일반 엔진 + 리스크 | O | 현재 지원 |
| 레짐 + 사용자 전략 | O | fallback으로 사용 |
| CSV + 샘플 | X | 데이터 소스 중 하나만 |

**불가 조합 시 메시지 예시**:
- "CSV 데이터와 샘플 데이터는 동시에 사용할 수 없습니다."

---

## 9. 남은 확장 포인트

1. **PersistentJobStore**: DB 또는 Redis 기반. 멀티 인스턴스 확장.
2. **Job timeout**: @Async timeout + graceful shutdown.
3. **Stale job 정리**: 스케줄러로 오래된 job 삭제.
4. **레짐 포지션 정책**: HOLD/CLOSE_ALL/NO_NEW_ENTRY 선택.
5. **멀티 심볼 CSV**: symbol 컬럼 인식.
6. **디버그 로그 스트리밍**: 대용량 시 SSE/청크 전송.

---

## 10. 구현 순서 요약

1. **현재 구조 분석** ✓ (본 문서)
2. **공통 DTO/인터페이스** (AsyncOptions, AppliedOptions, *Summary)
3. **비동기 개선** (JobMetadata 확장, cancel, EventDriven 비동기)
4. **이벤트 엔진** (RiskEngine 연동, 이벤트 타입)
5. **디버그 로그** (DebugLogEntry, DebugLogSink)
6. **리스크** (RiskEvaluationResult, regimeFilter 선택)
7. **레짐** (hysteresis, RegimeSummary)
8. **CSV** (CsvBarValidator, ValidationResult)
9. **프론트** (옵션 객체화, 결과 요약)
10. **테스트**
11. **문서**

---

## 부록: 이벤트 흐름 개요

```
OnBarEvent
  → (next-bar-open: pending 처리)
  → getSignal → OnSignalEvent
  → 진입 결정 → OnDecisionEvent(ENTRY_LONG)
  → RiskEngine.allowEntry (optional) → false 시 OnRiskBlockedEvent, return
  → OrderExecutor.executeEntry → OnOrderSubmittedEvent
  → (체결) → OnOrderFilledEvent, OnPositionOpenedEvent
  → (청산) → OnDecisionEvent(EXIT_*), OnOrderSubmittedEvent
  → OnOrderFilledEvent, OnPositionClosedEvent
  → OnBacktestFinishedEvent
```
