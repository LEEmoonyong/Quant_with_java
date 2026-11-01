package backtest.service.data;

/**
 * 캔들 가격 모드.
 * 백테스트, 차트, 지표 계산이 모두 동일한 기준을 사용하도록 정책 명확화.
 */
public enum CandlePriceMode {
    /** 합성/시뮬레이션 데이터 (SampleMarketDataProvider) — 실제 시장 가격 아님 */
    SYNTHETIC,
    /** 원시 OHLC (split/dividend 미반영) */
    RAW,
    /** split-adjusted OHLC */
    SPLIT_ADJUSTED,
    /** split + dividend adjusted (total return) */
    TOTAL_RETURN_ADJUSTED,
    /** 실제 시장 데이터로부터 합성된 Virtual ETF 시계열 (구성종목의 평균 수익률 기반) */
    COMPOSITE_FROM_REAL;

    public String displayName() {
        return switch (this) {
            case SYNTHETIC -> "synthetic";
            case RAW -> "raw";
            case SPLIT_ADJUSTED -> "split-adjusted";
            case TOTAL_RETURN_ADJUSTED -> "total-return-adjusted";
            case COMPOSITE_FROM_REAL -> "composite-from-real";
        };
    }

    /** 실제 시장 가격 기반 여부 (가짜 합성 데이터인지 판별) */
    public boolean isRealMarketData() {
        return this != SYNTHETIC;
    }
}
