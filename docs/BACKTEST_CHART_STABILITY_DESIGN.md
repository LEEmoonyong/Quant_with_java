# 백테스트 차트 안정성 및 캔들차트 설계

## 1. 현재 문제 현상 요약

- **증상**: 사용자 전략 + 1분봉 + 1개월 실행 시 화면이 검게 되거나 깨짐
- **데이터 규모**: 1분봉 1개월 ≈ 22,000~43,000 bars (거래시간 가정)
- **영향**: equityCurve, drawdown, 차트, 테이블이 모두 대량 데이터 처리

## 2. 원인 후보 분석

| 후보 | 가능성 | 설명 |
|------|--------|------|
| Recharts 대량 포인트 렌더링 | ★★★★★ | 30k+ SVG 포인트 → DOM 비용, getStringSize 반복 호출로 프리즈/블랙 |
| Error boundary 없음 | ★★★★☆ | 차트 throw 시 전체 페이지 크래시 |
| NaN/Infinity 등 비정상 값 | ★★★☆☆ | equity/trade에 있으면 Recharts 예외 |
| Trade markers 과다 | ★★★☆☆ | 수백 건 거래 × 2(진입/청산) = 수백 marker |
| JSON 직렬화/역직렬화 | ★★☆☆☆ | 30k 숫자 ≈ 수백 KB, 대부분 브라우저 한계 미만 |

## 3. 가장 가능성 높은 실제 원인 (Top 5)

1. **Recharts 30k+ 포인트 렌더링** – 공식 이슈에서 20k+ 시 성능 문제 확인
2. **차트 컴포넌트 에러 시 Error Boundary 없음** – 예외 시 전체 UI 멈춤
3. **equity/drawdown에 비정상 수치** – 이전 MarginAccount 버그 등으로 NaN/Infinity 가능
4. **useEffect/state dependency** – 불필요한 리렌더로 차트 재계산 반복
5. **candle 데이터 미전달** – 프론트에 캔들 없어 타임축 정합성 확보 어려움

## 4. 개선 설계

- **Downsampling**: equity/drawdown/candle → 2000 포인트 이하로 제한
- **Validation**: NaN/Infinity/null 제거, timestamp 정렬 검증
- **ChartErrorBoundary**: 차트 영역만 폴백 처리
- **candleSeries + tradeMarkers**: 백엔드 응답에 추가, 대량 시 backend downsampling
- **성능 임계치**: bars > 5000 → 경고, > 1000 → downsampling 적용

## 5. 구현 요약

### 추가/수정 클래스·파일

**백엔드**
- `CandleDto.java` (신규)
- `TradeMarkerDto.java` (신규)
- `BacktestResponseDto.java` – candleSeries, tradeMarkers 필드 추가
- `BacktestApiService.java` – buildCandleSeries, buildTradeMarkers, toResponse 수정

**프론트**
- `ChartErrorBoundary.tsx` (신규)
- `useBacktestChartData.ts` (신규) – validation, downsampling
- `BacktestCandleChart.tsx` (신규) – lightweight-charts 기반 캔들 + 매수/매도 마커
- `EquityChart.tsx` – useMemo, NaN 체크
- `DrawdownChart.tsx` – useMemo, NaN 체크
- `BacktestPage.tsx` – BacktestChartsSection, ChartErrorBoundary, useBacktestChartData 적용

### 백엔드 응답 변경

- `candleSeries`: List<CandleDto> (timestamp, open, high, low, close, volume), bars > 2000 시 stride downsampling
- `tradeMarkers`: List<TradeMarkerDto> (timestamp, side, price, quantity, tradeIndex, label), 최대 250건 거래(500 markers)

### 성능/안정성 대응

- equity/drawdown: 2000 포인트 초과 시 frontend downsampling
- candles: 2000 초과 시 backend stride downsampling
- tradeMarkers: 500개 제한
- ChartErrorBoundary로 차트 예외 시 폴백 UI 표시
- NaN/Infinity/null sanitization
