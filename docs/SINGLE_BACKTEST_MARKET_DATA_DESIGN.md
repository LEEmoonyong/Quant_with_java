# 단일 백테스트 실전 개선 설계

## 1. 현재 구조 문제점

### 프론트엔드
- **데이터 소스**: 샘플 데이터(barCount) 또는 CSV만 지원. 종목/기간 개념 없음
- **UI 순서**: 전략 → 봉 개수 → 실행 옵션. 종목/봉타입/기간 선택 없음
- **검증**: barCount만 있고 날짜 범위 검증 없음

### 백엔드
- **데이터 로딩**: `bars`를 요청에 담아 받음. symbol/timeframe/dateRange 미지원
- **MarketDataService**: 없음. 실거래 데이터 로드 경로 없음
- **Timeframe/Resampling**: 개념 없음

### 데이터 흐름
```
현재: [barCount 또는 CSV] → bars → BacktestEngine
목표: [symbol + timeframe + startDate + endDate] → MarketDataService → bars → BacktestEngine
      또는 [CSV] → parse → bars (기존 유지)
      또는 [sample] → barCount → generateSampleBars (하위 호환)
```

---

## 2. 개선 설계

### 2.1 데이터 소스 모드
| 모드 | 입력 | 데이터 획득 |
|------|------|-------------|
| **market** | symbol, timeframe, startDate, endDate | MarketDataService.load() |
| **sample** | barCount 또는 startDate/endDate | generateSampleBars (기존) |
| **csv** | rawCsv | parseCsvBars (기존) |

### 2.2 Timeframe enum
- `M1`, `M3`, `M5`, `M10`, `M15`, `M30`, `H1`, `H4`, `D1`, `W1`, `MN1`, `Y1`
- 표시: 1분봉, 3분봉, 5분봉, ... 일봉, 주봉, 월봉, 년봉

### 2.3 MarketDataRequest
```java
record MarketDataRequest(
    String symbol,
    Timeframe timeframe,
    LocalDate startDate,
    LocalDate endDate
)
```

### 2.4 MarketDataService (Stub)
- 현재: 실거래 API 없음 → symbol별 deterministic 샘플 데이터 생성
- symbol 해시로 seed 고정 → 동일 symbol은 동일 시퀀스
- timeframe에 따라 봉 간격 생성 (일봉: 1 bar/day, 1시간봉: 24 bars/day 등)
- startDate ~ endDate 범위 내 bars 반환

### 2.5 Resampler (추후)
- lower → higher 변환 시 OHLCV 규칙: open=첫값, high=max, low=min, close=마지막, volume=sum
- 현재는 MarketDataService에서 직접 요청 timeframe으로 생성

---

## 3. 요청/응답 DTO 변경

### BacktestRequestDto 확장
```java
// 기존 유지
StrategyParamsDto strategy,
List<BarDto> bars,  // bars 있으면 우선 사용 (CSV/sample)
BacktestConfigDto config,
...

// 신규 (optional, market 모드용)
String symbol,
String timeframe,   // M1, D1 등
String startDate,   // ISO 8601 YYYY-MM-DD
String endDate,

// bars가 없고 symbol+timeframe+startDate+endDate 있으면 MarketDataService 호출
```

### BacktestResponseDto 확장
```java
// 신규
String symbol,
String timeframe,
String startDate,
String endDate,
Integer loadedBarCount,
String dataSource,   // "market" | "sample" | "csv"
Boolean resampled
```

---

## 4. 추가/수정 클래스

| 클래스 | 역할 |
|--------|------|
| `Timeframe` | enum (M1~Y1) |
| `MarketDataRequest` | symbol, timeframe, startDate, endDate |
| `MarketDataService` | load(MarketDataRequest) → List<Bar> |
| `SampleMarketDataProvider` | symbol별 deterministic 샘플 생성 |
| `BacktestRequestDto` | symbol, timeframe, startDate, endDate 추가 |
| `BacktestResponseDto` | symbol, timeframe, startDate, endDate, loadedBarCount, dataSource 추가 |

---

## 5. Validation 정책

- **market 모드**: symbol 필수, timeframe 필수, startDate ≤ endDate
- **sample 모드**: barCount 또는 (startDate, endDate)
- **csv 모드**: rawCsv 필수
- **실행 불가**: 종목 미선택(market 모드), 봉타입 미선택, 기간 미선택/역전

---

## 6. 남은 확장 포인트

- 실제 시세 API 연동 (Yahoo, Alpha Vantage 등)
- Resampler: 1m → 5m 등 하위→상위 변환
- 멀티 종목 백테스트
- timezone 명시 (현재 시스템 기본 사용)
