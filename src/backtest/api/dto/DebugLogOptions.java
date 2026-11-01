package backtest.api.dto;

/**
 * 디버그 로그 수집 옵션.
 */
public record DebugLogOptions(
        boolean enabled,
        Integer maxEntries,
        boolean includeCondensedSummary
) {
    public static final int DEFAULT_MAX_ENTRIES = 10_000;

    public static DebugLogOptions disabled() {
        return new DebugLogOptions(false, null, false);
    }

    public static DebugLogOptions ofEnabled() {
        return new DebugLogOptions(true, DEFAULT_MAX_ENTRIES, true);
    }

    public static DebugLogOptions ofEnabled(Integer maxEntries, boolean includeCondensedSummary) {
        return new DebugLogOptions(true, maxEntries != null ? maxEntries : DEFAULT_MAX_ENTRIES, includeCondensedSummary);
    }
}
