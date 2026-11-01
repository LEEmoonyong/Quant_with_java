# Job 시스템 영속화 설계

## 1. 현재 구조 문제점

| 문제 | 설명 |
|------|------|
| **인메모리 전용** | JobStore가 ConcurrentHashMap 기반. 서버 재시작 시 모든 Job 상태 소실 |
| **복구 불가** | RUNNING 중 재시작 시 해당 Job 영구 손실, 클라이언트 404 |
| **확장 제한** | Redis/PostgreSQL 등 외부 저장소로 교체 시 전체 JobStore 로직 수정 필요 |
| **상태 불명확** | updatedAt 없음, resultLocation 미지원, CANCELLED 상태 미지원 |
| **저장소 결합** | BacktestJobService가 JobStore(구체 클래스)에 직접 의존 |

## 2. 새 구조 설계

### 2.1 인터페이스 분리

```
JobRepository (interface)
    ├── InMemoryJobRepository   (기본, matchIfMissing=true)
    └── FileJobRepository       (spring.job.repository=file)
```

- **JobRepository**: `save(meta, result)`, `findById`, `update`, `exists`, `findMetadataById`
- **JobMetadata**: jobId, type, status, progress, errorLog, resultLocation, createdAt, updatedAt, completedAt
- **JobRecord**: metadata + result (조회 시)

### 2.2 Job 메타데이터 필드

| 필드 | 타입 | 설명 |
|------|------|------|
| jobId | String | 고유 ID |
| type | BacktestJobType | SINGLE / COMPARE |
| status | BacktestJobStatus | PENDING / RUNNING / COMPLETED / FAILED / CANCELLED |
| progress | int | 0~100 |
| errorLog | String | 실패 시 스택 트레이스 |
| resultLocation | String | 결과 파일/키 경로 (File 시 상대 경로) |
| createdAt | Instant | 생성 시각 |
| updatedAt | Instant | 마지막 갱신 시각 |
| completedAt | Instant | 종료 시각 (완료/실패/취소) |

### 2.3 FileJobRepository

- **경로**: `{base-dir}/{jobId}.meta.json`, `{base-dir}/{jobId}.result.json`
- **설정**: `spring.job.repository=file`, `spring.job.file.base-dir=jobs`
- **영속화**: 메타데이터와 결과를 JSON으로 저장, 서버 재시작 후에도 복구 가능

### 2.4 상태 전이

```
                    ┌─────────────┐
                    │   PENDING   │
                    └──────┬──────┘
                           │
              ┌────────────┼────────────┐
              │            │            │
              ▼            ▼            ▼
       ┌──────────┐  ┌──────────┐  ┌──────────┐
       │ RUNNING  │  │CANCELLED │  │ (대기)   │
       └────┬─────┘  └──────────┘  └──────────┘
            │
    ┌───────┼───────┐
    │       │       │
    ▼       ▼       ▼
┌────────┐ ┌───────┐ ┌─────────┐
│COMPLETED│ │FAILED │ │CANCELLED│
└────────┘ └───────┘ └─────────┘
```

| 전이 | 조건 |
|------|------|
| PENDING → RUNNING | 실행 시작 시 |
| PENDING → CANCELLED | 사용자 취소 (추후 API 확장) |
| RUNNING → COMPLETED | 성공 완료 |
| RUNNING → FAILED | 예외 발생 |
| RUNNING → CANCELLED | 사용자 취소 (추후) |

- **종료 상태(터미널)**: COMPLETED, FAILED, CANCELLED — 이후 변경 없음
- **transitionToRunning**: PENDING일 때만 RUNNING으로 전이, 그 외는 무시

## 3. 수정 파일 목록

| 파일 | 작업 |
|------|------|
| `JobRepository.java` | **신규** 인터페이스 |
| `JobMetadata.java` | **신규** 메타데이터 모델 |
| `JobRecord.java` | **신규** 조회 결과 래퍼 |
| `InMemoryJobRepository.java` | **신규** 인메모리 구현 |
| `FileJobRepository.java` | **신규** 파일 기반 구현 |
| `JobRepositoryProperties.java` | **신규** 설정 |
| `JobConfig.java` | **신규** 설정 활성화 |
| `BacktestJobStatus.java` | CANCELLED 추가 |
| `BacktestJobService.java` | JobRepository 사용, transitionToRunning |
| `JobStore.java` | **삭제** |
| `application.properties` | job 설정 예시 주석 추가 |

## 4. 운영 환경 추가 작업

### 4.1 File 모드 적용

```properties
spring.job.repository=file
spring.job.file.base-dir=/var/app/backtest/jobs
```

- `base-dir`에 쓰기 권한 필요
- 디렉터리 없으면 자동 생성

### 4.2 서버 재시작 후 RUNNING 처리

- 현재: 재시작 시 RUNNING Job은 그대로 남음 (File에 저장된 상태)
- 권장: 기동 시 `RUNNING` → `FAILED` 로 일괄 전환하는 복구 Job 실행
- 또는: `RUNNING` 유지 후 `/result` 요청 시 409 등으로 "재시작으로 결과 없음" 응답

### 4.3 Redis/PostgreSQL 확장

- `RedisJobRepository`, `PostgresJobRepository` 등 `JobRepository` 구현 추가
- `@ConditionalOnProperty(name = "spring.job.repository", havingValue = "redis")` 등으로 선택
- Redis: 메타는 Hash, 결과는 JSON 문자열
- PostgreSQL: `job_metadata`, `job_result` 테이블 정의

### 4.4 모니터링

- `JobRepository.findMetadataById`로 status별 집계
- 오래된 COMPLETED/FAILED Job 정리(파일 삭제, DB 보관 기간) 정책 수립

### 4.5 취소 API

- `PATCH /api/jobs/{jobId}/cancel` 추가
- PENDING/RUNNING → CANCELLED 전이
- 비동기 실행 중단은 Executor 등에 `Future` 관리 필요
