package backtest.api.dto;

/**
 * 백테스트 설정 DTO.
 * commission/slippage/tax: 비율(0~1). positionSizingMode: FULL_CAPITAL | FIXED_CASH | PERCENT_OF_CAPITAL | FIXED_SHARES.
 */
public record BacktestConfigDto(
        Double initialCapital,
        Double feeRate,
        Double slippageRate,
        Double taxPercent,
        Double leverage,
        Double maintenanceMarginRate,
        Double liquidationMarginLevel,
        Double borrowFeeRateAnnual,
        Integer warmupBars,
        String positionSizingMode,
        Double positionSizeValue
) {
    public static final String FULL_CAPITAL = "FULL_CAPITAL";
    public static final String FIXED_CASH = "FIXED_CASH";
    public static final String PERCENT_OF_CAPITAL = "PERCENT_OF_CAPITAL";
    public static final String FIXED_SHARES = "FIXED_SHARES";

    public BacktestConfigDto {
        initialCapital = initialCapital != null && initialCapital > 0 ? initialCapital : 10_000_000.0;
        feeRate = feeRate != null && feeRate >= 0 ? feeRate : 0.001;
        slippageRate = slippageRate != null && slippageRate >= 0 ? slippageRate : 0.0005;
        taxPercent = taxPercent != null && taxPercent >= 0 ? taxPercent : 0.0;
        leverage = leverage != null && leverage > 0 ? leverage : 1.0;
        maintenanceMarginRate = maintenanceMarginRate != null ? maintenanceMarginRate : 0.8;
        liquidationMarginLevel = liquidationMarginLevel != null ? liquidationMarginLevel : 1.0;
        borrowFeeRateAnnual = borrowFeeRateAnnual != null ? borrowFeeRateAnnual : 0.05;
        warmupBars = warmupBars != null && warmupBars >= 0 ? warmupBars : 0;
        positionSizingMode = positionSizingMode != null && !positionSizingMode.isBlank() ? positionSizingMode : FULL_CAPITAL;
        positionSizeValue = positionSizeValue != null && positionSizeValue >= 0 ? positionSizeValue : null;
    }

    public BacktestConfigDto(Double initialCapital, Double feeRate, Double slippageRate) {
        this(initialCapital, feeRate, slippageRate, null, 1.0, 0.8, 1.0, 0.05, 0, null, null);
    }
}
