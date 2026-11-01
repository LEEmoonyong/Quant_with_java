package backtest.engine;

import backtest.engine.bias.BiasPreventionConfig;
import backtest.engine.execution.ExecutionConfig;
import backtest.engine.sizing.ConfigDrivenSizing;
import backtest.engine.sizing.FixedPercentSizing;
import backtest.engine.sizing.PositionSizingStrategy;

/**
 * 백테스트 실행 설정.
 * 레버리지, 증거금, 차입비용, 편향 방지, 세금, warmup, 포지션 사이징 모드 포함.
 */
public record BacktestConfig(
        double initialCapital,
        double feeRate,
        double slippageRate,
        double taxRate,
        double leverage,
        double maintenanceMarginRate,
        double liquidationMarginLevel,
        double borrowFeeRateAnnual,
        double maxLossPctPerAccount,
        int warmupBars,
        String positionSizingMode,
        Double positionSizeValue,
        BiasPreventionConfig biasPrevention,
        ExecutionConfig executionConfig,
        PositionSizingStrategy defaultPositionSizing
) {
    public BacktestConfig(double initialCapital, double feeRate, double slippageRate) {
        this(initialCapital, feeRate, slippageRate, 0, 1.0, 0.8, 1.0, 0.05, 0.02, 0, null, null, null, null, null);
    }

    public BacktestConfig(double initialCapital, double feeRate, double slippageRate,
                          double leverage, double maintenanceMarginRate, double liquidationMarginLevel,
                          double borrowFeeRateAnnual) {
        this(initialCapital, feeRate, slippageRate, 0, leverage, maintenanceMarginRate,
                liquidationMarginLevel, borrowFeeRateAnnual, 0.02, 0, null, null, null, null, null);
    }

    public BacktestConfig(double initialCapital, double feeRate, double slippageRate,
                          double leverage, double maintenanceMarginRate, double liquidationMarginLevel,
                          double borrowFeeRateAnnual, BiasPreventionConfig biasPrevention) {
        this(initialCapital, feeRate, slippageRate, 0.0, leverage, maintenanceMarginRate,
                liquidationMarginLevel, borrowFeeRateAnnual, 0.02, 0, null, null, biasPrevention, null, null);
    }

    public BacktestConfig {
        if (initialCapital <= 0 || feeRate < 0 || slippageRate < 0 || taxRate < 0) {
            throw new IllegalArgumentException("잘못된 설정값입니다.");
        }
        leverage = leverage <= 0 ? 1.0 : leverage;
        warmupBars = warmupBars < 0 ? 0 : warmupBars;
    }

    public BiasPreventionConfig biasPrevention() {
        return biasPrevention != null ? biasPrevention : BiasPreventionConfig.legacy();
    }

    public ExecutionConfig executionConfig() {
        if (executionConfig != null) return executionConfig;
        double rate = biasPrevention().allowZeroSlippage() ? slippageRate : Math.max(slippageRate, 0.0001);
        return ExecutionConfig.legacy(rate);
    }

    /** 계좌당 최대 손실 비율. 0~1. 기본 2% */
    public double maxLossPctPerAccount() {
        return maxLossPctPerAccount >= 0 && maxLossPctPerAccount <= 1 ? maxLossPctPerAccount : 0.02;
    }

    public PositionSizingStrategy defaultPositionSizing() {
        return defaultPositionSizing != null ? defaultPositionSizing : FixedPercentSizing.defaultSizing();
    }

    /** 설정된 포지션 사이징 모드가 있으면 ConfigDrivenSizing, 없으면 전략 기본 사이징 사용 */
    public PositionSizingStrategy effectivePositionSizing(Strategy strategy) {
        String mode = positionSizingMode != null && !positionSizingMode.isBlank() ? positionSizingMode : null;
        if (mode == null) return strategy != null ? strategy.positionSizingStrategy() : defaultPositionSizing();
        double value = positionSizeValue != null && positionSizeValue >= 0 ? positionSizeValue : 0;
        if (ConfigDrivenSizing.FULL_CAPITAL.equalsIgnoreCase(mode))
            return new ConfigDrivenSizing(ConfigDrivenSizing.FULL_CAPITAL, 0);
        if (value <= 0) return strategy != null ? strategy.positionSizingStrategy() : defaultPositionSizing();
        return new ConfigDrivenSizing(mode, value);
    }

    public static BacktestConfig defaults() {
        return new BacktestConfig(10_000_000, 0.001, 0.0005, 0, 1.0, 0.8, 1.0, 0.05, 0.02, 0, null, null, null, null, null);
    }

    public static BacktestConfig conservative() {
        return new BacktestConfig(10_000_000, 0.001, 0.0005, 0, 1.0, 0.8, 1.0, 0.05, 0.02, 0, null, null,
                BiasPreventionConfig.conservative(), null, null);
    }
}
