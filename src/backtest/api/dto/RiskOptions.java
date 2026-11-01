package backtest.api.dto;

/**
 * 리스크 관리 옵션.
 */
public record RiskOptions(
        boolean enabled,
        RiskConfigDto config
) {
    public static RiskOptions disabled() {
        return new RiskOptions(false, null);
    }

    public static RiskOptions enabled(RiskConfigDto config) {
        return new RiskOptions(true, config);
    }
}
