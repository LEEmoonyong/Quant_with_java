package backtest.api.dto;

/**
 * 실제 적용된 백테스트 옵션. 결과 summary에 포함.
 */
public record AppliedOptions(
        boolean async,
        boolean eventDriven,
        boolean debugLog,
        boolean risk,
        boolean regime,
        String dataSource
) {
    /** dataSource: "sample" | "csv" */
    public static AppliedOptions of(boolean async, boolean eventDriven, boolean debugLog,
                                    boolean risk, boolean regime, String dataSource) {
        return new AppliedOptions(async, eventDriven, debugLog, risk, regime, dataSource);
    }
}
