package backtest.api.dto;

/**
 * 비동기 실행 옵션.
 */
public record AsyncOptions(
        boolean enabled,
        Integer timeoutSeconds
) {
    public static AsyncOptions disabled() {
        return new AsyncOptions(false, null);
    }

    public static AsyncOptions enabled(int timeoutSeconds) {
        return new AsyncOptions(true, timeoutSeconds);
    }
}
