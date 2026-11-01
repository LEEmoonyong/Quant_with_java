package backtest.engine.data;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 봉 타입(interval/timeframe) enum.
 * intraday: 1m~4h, daily+: D1, W1, MN1, Y1
 * resample: 하위 봉에서 상위 봉으로 변환 가능 여부
 */
public enum Timeframe {
    M1("1분봉", 1, ChronoUnit.MINUTES, true),
    M3("3분봉", 3, ChronoUnit.MINUTES, true),
    M5("5분봉", 5, ChronoUnit.MINUTES, true),
    M10("10분봉", 10, ChronoUnit.MINUTES, true),
    M15("15분봉", 15, ChronoUnit.MINUTES, true),
    M30("30분봉", 30, ChronoUnit.MINUTES, true),
    H1("1시간봉", 1, ChronoUnit.HOURS, true),
    H4("4시간봉", 4, ChronoUnit.HOURS, true),
    D1("일봉", 1, ChronoUnit.DAYS, false),
    W1("주봉", 1, ChronoUnit.WEEKS, false),
    MN1("월봉", 1, ChronoUnit.MONTHS, false),
    Y1("년봉", 1, ChronoUnit.YEARS, false);

    private final String displayName;
    private final int amount;
    private final ChronoUnit unit;
    private final boolean intraday;

    Timeframe(String displayName, int amount, ChronoUnit unit, boolean intraday) {
        this.displayName = displayName;
        this.amount = amount;
        this.unit = unit;
        this.intraday = intraday;
    }

    public String displayName() { return displayName; }
    public boolean isIntraday() { return intraday; }

    public Duration toDuration() {
        return Duration.of(amount, unit);
    }

    /** 분 단위 크기 (비교용). 일봉=1440, 주봉=10080 등 */
    public long toMinutes() {
        return switch (this) {
            case M1 -> 1;
            case M3 -> 3;
            case M5 -> 5;
            case M10 -> 10;
            case M15 -> 15;
            case M30 -> 30;
            case H1 -> 60;
            case H4 -> 240;
            case D1 -> 1440;
            case W1 -> 10080;
            case MN1 -> 43200;  // ~30일
            case Y1 -> 525600;  // ~365일
        };
    }

    /** lower에서 이 timeframe으로 resample 가능 여부 */
    public boolean canResampleFrom(Timeframe lower) {
        return lower != null && lower.toMinutes() < this.toMinutes();
    }

    /** 직접 생성 지원 (provider가 이 TF로 바로 만들어줄 수 있음) */
    public boolean isDirectlySupported() {
        return true;  // 모든 TF 직접 지원
    }

    public static Timeframe from(String s) {
        if (s == null || s.isBlank()) return null;
        String u = s.trim().toUpperCase();
        return switch (u) {
            case "M1", "1M", "1MIN" -> M1;
            case "M3", "3M", "3MIN" -> M3;
            case "M5", "5M", "5MIN" -> M5;
            case "M10", "10M", "10MIN" -> M10;
            case "M15", "15M", "15MIN" -> M15;
            case "M30", "30M", "30MIN" -> M30;
            case "H1", "1H", "1HOUR" -> H1;
            case "H4", "4H", "4HOUR" -> H4;
            case "D1", "1D", "1DAY", "D" -> D1;
            case "W1", "1W", "1WEEK", "W" -> W1;
            case "MN1", "1MN", "1MONTH", "M", "MO" -> MN1;
            case "Y1", "1Y", "1YEAR", "Y" -> Y1;
            default -> null;
        };
    }
}
