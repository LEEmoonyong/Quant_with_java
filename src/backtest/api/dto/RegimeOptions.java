package backtest.api.dto;

/**
 * 레짐 필터 옵션.
 */
public record RegimeOptions(
        boolean enabled,
        RegimeConfigDto config
) {
    public static RegimeOptions disabled() {
        return new RegimeOptions(false, null);
    }

    public static RegimeOptions enabled(RegimeConfigDto config) {
        return new RegimeOptions(true, config);
    }
}
