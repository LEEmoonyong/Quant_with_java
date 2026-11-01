package backtest.portfolio;

import java.time.DayOfWeek;
import java.time.LocalDate;

/**
 * 리밸런싱 주기.
 */
public enum RebalanceSchedule {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY;

    public boolean shouldRebalance(LocalDate date, LocalDate lastRebalance) {
        return switch (this) {
            case NONE -> false;
            case DAILY -> true;
            case WEEKLY -> lastRebalance == null || date.getDayOfWeek() == DayOfWeek.MONDAY;
            case MONTHLY -> lastRebalance == null || date.getDayOfMonth() == 1;
        };
    }
}
