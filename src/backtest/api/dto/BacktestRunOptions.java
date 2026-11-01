package backtest.api.dto;

/**
 * 백테스트 실행 시 적용할 옵션들.
 * 단순 boolean이 아닌 명확한 설정 객체로 정리.
 */
public record BacktestRunOptions(
        AsyncOptions async,
        EventDrivenOptions eventDriven,
        DebugLogOptions debugLog,
        RiskOptions risk,
        RegimeOptions regime
) {
    public static BacktestRunOptions defaults() {
        return new BacktestRunOptions(
                AsyncOptions.disabled(),
                EventDrivenOptions.disabled(),
                DebugLogOptions.disabled(),
                RiskOptions.disabled(),
                RegimeOptions.disabled()
        );
    }
}
