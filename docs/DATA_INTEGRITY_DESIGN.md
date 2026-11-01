# 데이터 정합성 개선 설계

## 1. 현재 문제 현상 요약

- **증상**: 실제 시장 데이터(AAPL 종가 ~257달러)와 프로그램 차트/백테스트 값(~115달러)이 불일치
- **차트 형태**: 실제 가격 흐름과 다르게 표시
- **근본 원인**: 현재 시스템은 **실제 시장 데이터를 사용하지 않음**
  - `ExternalApiMarketDataProvider`: API 미구현, 빈 결과 반환
  - `SampleMarketDataProvider`: 합성 데이터 생성 (symbol hash 기반 ~100 근처 시작 → random walk)
  - AAPL의 115.87은 SampleMarketDataProvider의 합성 가격

## 2. 원인 후보 분석

| 순위 | 원인 | 점검 결과 |
|------|------|-----------|
| 1 | **실제 시세 대신 합성 데이터 사용** | ✅ 확정: SampleMarketDataProvider가 100 근처 합성 가격 생성 |
| 2 | 백테스트=adjusted, 차트=raw 혼용 | 현재 Bar에 adjusted/raw 구분 없음, 동일 bars 사용 |
| 3 | chart vs backtest가 다른 API/캐시 사용 | ❌ 동일 LoadResult.bars 사용, 캐시 없음 |
| 4 | 종료일 exclusive로 마지막 봉 누락 | SampleMarketDataProvider는 endDate inclusive로 설계됨 |
| 5 | timezone 변환으로 마지막 거래일 누락 | LocalDate/LocalDateTime 사용, 별도 timezone 변환 없음 |
| 6 | candleSeries downsampling 시 마지막 봉 누락 | ✅ 수정함: first/last 봉 항상 포함 |
| 7 | 프론트 sanitizeCandles 재다운샘플 시 마지막 봉 누락 | ✅ 수정함: 마지막 봉 보존 |

## 3. 가장 가능성 높은 실제 원인

1. **합성 데이터 사용** – 외부 API 미연동으로 SampleMarketDataProvider 합성 가격 사용
2. **마지막 봉 누락** – buildCandleSeries/sanitizeCandles의 step 샘플링으로 마지막 close 누락 가능

## 4. 데이터 정책 (raw/adjusted)

| 구분 | 정책 |
|------|------|
| OHLC 백테스트 | Provider가 반환하는 그대로 사용 (RAW 또는 SPLIT_ADJUSTED 등) |
| 차트 표시 | 백테스트와 동일 bars 기반 candleSeries |
| 지표 계산 | 동일 bars |
| CandlePriceMode | SYNTHETIC(합성) / RAW / SPLIT_ADJUSTED / TOTAL_RETURN_ADJUSTED |

## 5. 개선 설계

- **Single source of truth**: MarketDataService.load()가 유일한 시세 원천
- **LoadResult 확장**: actualFirstTs, actualLastTs, priceMode
- **MarketContextDto 확장**: actualLoadedStart, actualLoadedEnd, priceMode, lastCandleClose
- **buildCandleSeries**: first/last 봉 항상 포함 (uniform sampling)
- **프론트 sanitizeCandles**: 마지막 봉 보존
- **CandlePriceMode enum**: 가격 모드 명시

## 6. 추가/수정 클래스 목록

| 클래스 | 작업 |
|--------|------|
| `CandlePriceMode.java` | 신규 |
| `MarketDataProvider` | priceMode() default 메서드 추가 |
| `SampleMarketDataProvider` | priceMode() SYNTHETIC 반환 |
| `MarketDataService.LoadResult` | actualFirstTs, actualLastTs, priceMode 필드 추가 |
| `BacktestResponseDto.MarketContextDto` | actualLoadedStart, actualLoadedEnd, priceMode, lastCandleClose 추가 |

## 7. 수정 파일 목록

- `src/backtest/service/data/CandlePriceMode.java` (신규)
- `src/backtest/service/data/MarketDataProvider.java`
- `src/backtest/service/data/SampleMarketDataProvider.java`
- `src/backtest/service/MarketDataService.java`
- `src/backtest/api/dto/BacktestResponseDto.java`
- `src/backtest/api/service/BacktestApiService.java`
- `frontend/src/types.ts`
- `frontend/src/hooks/useBacktestChartData.ts`
- `frontend/src/components/charts/BacktestCandleChart.tsx`
- `frontend/src/pages/BacktestPage.tsx`

## 8. 프론트 변경 사항

- MarketContextDto 확장 타입 반영
- sanitizeCandles: 마지막 봉 보존 downsampling
- BacktestCandleChart: marketContext props로 symbol/timeframe/priceMode/loaded range 표시
- 결과 요약: actualLoadedStart/End, priceMode, lastCandleClose 표시

## 9. 결과 summary 추가 항목

- Symbol, Timeframe
- Requested Start/End
- Actual Loaded Start/End
- Bar Count
- Price Mode (raw/synthetic/split-adjusted)
- Data Source
- Last Candle Close

## 10. 남은 주의사항

- **실제 시장 데이터**: ExternalApiMarketDataProvider 구현 필요 (Yahoo Finance, Alpha Vantage 등)
- **API 키 설정**: `market.data.provider.api-key` 설정 시 external provider 우선 시도
- **Provider 순서**: id 알파벳 순 → external-yahoo → sample. external이 빈 결과면 sample 폴백
