package backtest.engine.bias;

import backtest.engine.execution.ExecutionTiming;

/**
 * 편향 방지 설정.
 */
public record BiasPreventionConfig(
        ExecutionTiming executionTiming,
        double volumeFillLimitPct,
        boolean allowZeroSlippage,
        boolean enforceLookAheadGuard,
        DelistHandling delistHandling
) {
    public BiasPreventionConfig {
        volumeFillLimitPct = Math.max(0.01, Math.min(1.0, volumeFillLimitPct));
    }

    /** 보수적 기본값: 다음 봉 시가 체결, look-ahead 검사 활성화 */
    public static BiasPreventionConfig conservative() {
        return new BiasPreventionConfig(
                ExecutionTiming.NEXT_BAR_OPEN,
                0.1,
                false,
                true,
                DelistHandling.FORCE_EXIT_AT_CLOSE
        );
    }

    /** 기존 동작 유지: 당일 종가 체결, look-ahead 검사 비활성화 */
    public static BiasPreventionConfig legacy() {
        return new BiasPreventionConfig(
                ExecutionTiming.SAME_BAR_CLOSE,
                1.0,
                true,
                false,
                DelistHandling.IGNORE
        );
    }

    public enum DelistHandling {
        IGNORE,             // 상장폐지 미처리
        FORCE_EXIT_AT_CLOSE // 마지막 봉 종가로 강제 청산
    }
}
