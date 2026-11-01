package backtest.engine.data;

import backtest.engine.Bar;

import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 하위 봉 → 상위 봉 Resampling.
 * OHLCV 규칙: open=첫값, high=max, low=min, close=마지막, volume=합계
 */
public final class Resampler {

    private Resampler() {}

    /**
     * lower timeframe bars를 higher timeframe으로 변환.
     * @param bars 정렬된 하위 봉 (timestamp 오름차순)
     * @param higher 목표 상위 timeframe
     * @return resampled bars
     */
    public static List<Bar> resample(List<Bar> bars, Timeframe higher) {
        if (bars == null || bars.isEmpty() || higher == null) {
            return List.of();
        }
        List<Bar> sorted = new ArrayList<>(bars);
        sorted.sort(Comparator.comparing(Bar::timestamp));

        List<Bar> result = new ArrayList<>();
        Bar first = sorted.get(0);
        LocalDateTime bucketStart = alignToHigher(first.timestamp(), higher);

        double open = first.open();
        double high = first.high();
        double low = first.low();
        double close = first.close();
        long volume = first.volume();

        for (int i = 1; i < sorted.size(); i++) {
            Bar b = sorted.get(i);
            LocalDateTime barBucket = alignToHigher(b.timestamp(), higher);

            if (barBucket.equals(bucketStart)) {
                high = Math.max(high, b.high());
                low = Math.min(low, b.low());
                close = b.close();
                volume += b.volume();
            } else {
                result.add(new Bar(bucketStart, open, high, low, close, volume));
                bucketStart = barBucket;
                open = b.open();
                high = b.high();
                low = b.low();
                close = b.close();
                volume = b.volume();
            }
        }
        result.add(new Bar(bucketStart, open, high, low, close, volume));
        return result;
    }

    private static LocalDateTime alignToHigher(LocalDateTime t, Timeframe higher) {
        return switch (higher) {
            case M1 -> t.withSecond(0).withNano(0);
            case M3 -> {
                int m = (t.getMinute() / 3) * 3;
                yield t.withMinute(m).withSecond(0).withNano(0);
            }
            case M5 -> {
                int m = (t.getMinute() / 5) * 5;
                yield t.withMinute(m).withSecond(0).withNano(0);
            }
            case M10 -> {
                int m = (t.getMinute() / 10) * 10;
                yield t.withMinute(m).withSecond(0).withNano(0);
            }
            case M15 -> {
                int m = (t.getMinute() / 15) * 15;
                yield t.withMinute(m).withSecond(0).withNano(0);
            }
            case M30 -> {
                int m = (t.getMinute() / 30) * 30;
                yield t.withMinute(m).withSecond(0).withNano(0);
            }
            case H1 -> t.withMinute(0).withSecond(0).withNano(0);
            case H4 -> {
                int h = (t.getHour() / 4) * 4;
                yield t.withHour(h).withMinute(0).withSecond(0).withNano(0);
            }
            case D1 -> t.toLocalDate().atStartOfDay();
            case W1 -> t.toLocalDate()
                    .with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                    .atStartOfDay();
            case MN1 -> t.toLocalDate().withDayOfMonth(1).atStartOfDay();
            case Y1 -> t.toLocalDate().withDayOfYear(1).atStartOfDay();
        };
    }
}
