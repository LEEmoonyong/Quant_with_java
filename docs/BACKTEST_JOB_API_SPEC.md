# 백테스트 Job API 명세

## 개요

- 백테스트 작업 비동기 실행
- jobId 발급 후 상태/진행률/결과 조회
- SSE로 진행률 실시간 푸시
- 실패 시 스택트레이스 포함 로그 반환

---

## API 엔드포인트

### 1. 단일 백테스트 제출

```
POST /api/jobs/backtest
Content-Type: application/json
```

**Request Body**: `BacktestRequestDto` (기존 `/api/backtest`와 동일)

```json
{
  "strategy": { "strategyType": "MA_CROSSOVER", "params": { "shortPeriod": 5, "longPeriod": 20 } },
  "bars": [ ... ],
  "config": { "initialCapital": 10000000 }
}
```

**Response** `202 Accepted`
```json
{ "jobId": "uuid-string" }
```

---

### 2. 전략 비교 제출 (작업 큐)

```
POST /api/jobs/compare
Content-Type: application/json
```

**Request Body**: `BacktestCompareRequestDto` (기존 `/api/backtest/compare`와 동일)

```json
{
  "strategies": [ ... ],
  "bars": [ ... ],
  "config": { ... }
}
```

**Response** `202 Accepted`
```json
{ "jobId": "uuid-string" }
```

---

### 3. 실행 상태 조회

```
GET /api/jobs/{jobId}
```

**Response** `200 OK`
```json
{
  "jobId": "uuid",
  "type": "SINGLE",
  "status": "RUNNING",
  "progress": 50,
  "createdAt": "2024-01-15T10:00:00Z",
  "completedAt": null,
  "errorLog": null
}
```

| status   | 설명     |
|----------|----------|
| PENDING  | 대기     |
| RUNNING  | 실행 중  |
| COMPLETED| 완료     |
| FAILED   | 실패     |

---

### 4. 진행률 SSE 스트림

```
GET /api/jobs/{jobId}/progress
Accept: text/event-stream
```

**Response** `200 OK` (stream)

SSE 이벤트 예:
```
event: progress
data: {"jobId":"uuid","progress":25,"status":"RUNNING"}

event: progress
data: {"jobId":"uuid","progress":50,"status":"RUNNING"}

event: complete
data: {"jobId":"uuid","progress":100,"status":"COMPLETED"}
```

---

### 5. 결과 조회

```
GET /api/jobs/{jobId}/result
```

**Response** `200 OK` (COMPLETED 시)

- 단일 백테스트: `BacktestResponseDto`
- 전략 비교: `BacktestCompareResponseDto`

**Response** `409 Conflict` (미완료 시)
```json
{ "message": "작업이 아직 완료되지 않았습니다. status=RUNNING" }
```

---

### 6. 실패 로그 반환

```
GET /api/jobs/{jobId}/error
```

**Response** `200 OK` (FAILED 시)
```json
{
  "message": "java.lang.IllegalArgumentException: ...\n    at backtest.api..."
}
```

**Response** `404` (실패 로그 없음)

---

## 플로우 예시

1. `POST /api/jobs/backtest` → `{ "jobId": "abc-123" }`
2. `GET /api/jobs/abc-123/progress` (SSE) → 진행률 스트리밍
3. `GET /api/jobs/abc-123` → 상태 확인
4. `GET /api/jobs/abc-123/result` → 완료 시 결과 반환
