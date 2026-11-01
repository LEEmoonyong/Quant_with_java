package backtest.api.dto;

/**
 * 이벤트 기반 엔진 사용 여부.
 */
public record EventDrivenOptions(boolean enabled) {
    public static EventDrivenOptions disabled() {
        return new EventDrivenOptions(false);
    }

    public static EventDrivenOptions ofEnabled() {
        return new EventDrivenOptions(true);
    }
}
