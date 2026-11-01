package backtest.service.data;

import backtest.engine.Bar;
import backtest.engine.data.Timeframe;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic 샘플 데이터 생성 (실거래 API 미연동)
 */
/**
 * Deterministic 샘플 데이터 생성 (실거래 API 미연동).
 * 합성 가격: symbol hash 기반 시드로 100 근처 시작 → random walk.
 * 실제 시세가 아님. dataSource="sample" 및 priceMode=SYNTHETIC으로 명시.
 */
@Component
public class SampleMarketDataProvider implements MarketDataProvider {

    @Override
    public String id() {
        return "sample";
    }

    /** 외부 API 실패 시 최후 폴백. 낮은 우선순위(900). */
    @Override
    public int priority() {
        return 900;
    }

    @Override
    public CandlePriceMode priceMode() {
        return CandlePriceMode.SYNTHETIC;
    }

    /** M1~D1 직접 지원. W1/MN1/Y1는 D1 resample로 처리 */
    @Override
    public List<Timeframe> supportedTimeframes() {
        return List.of(Timeframe.M1, Timeframe.M3, Timeframe.M5, Timeframe.M10, Timeframe.M15,
                Timeframe.M30, Timeframe.H1, Timeframe.H4, Timeframe.D1);
    }

    @Override
    public List<Bar> load(String symbol, Timeframe timeframe, LocalDate start, LocalDate end) {
        if (symbol == null || symbol.isBlank() || timeframe == null || start == null || end == null) {
            return List.of();
        }
        if (start.isAfter(end)) {
            return List.of();
        }

        List<Bar> bars = new ArrayList<>();
        long seed = symbol.hashCode();
        double price = 100.0 * (0.9 + (seed % 100) / 500.0);

        LocalDateTime cursor = firstBarTime(start, timeframe);
        LocalDateTime endTime = endTime(end, timeframe);
        int maxBars = 50_000;

        while (cursor.isBefore(endTime) && bars.size() < maxBars) {
            seed = (seed * 9301 + 49297) % 233280;
            double raw = (seed / 233280.0 - 0.48) * 2;
            double change = timeframe.isIntraday()
                    ? Math.max(-0.3, Math.min(0.3, raw * 0.3))   // 인트라데이: 봉당 ±0.3% 제한
                    : Math.max(-3.0, Math.min(3.0, raw * 2));    // 일봉: ±3% 제한 (극단적 MDD 방지)
            double open = price;
            price = price * (1 + change / 100);
            price = Math.max(price, 0.01);
            double high = Math.max(open, price) * (1 + (seed % 1000) / 100000.0);
            double low = Math.min(open, price) * Math.max(0.99, 1 - (seed % 1000) / 100000.0);
            long volume = 500_000 + (Math.abs(seed) % 1_000_000);

            bars.add(new Bar(
                    cursor,
                    Math.round(open * 100) / 100.0,
                    Math.round(high * 100) / 100.0,
                    Math.round(low * 100) / 100.0,
                    Math.round(price * 100) / 100.0,
                    volume
            ));

            cursor = nextBarTime(cursor, timeframe);
        }

        return bars;
    }

    private LocalDateTime firstBarTime(LocalDate d, Timeframe tf) {
        if (!tf.isIntraday()) {
            return nextTradingDay(d);
        }
        return d.atTime(9, 0);
    }

    /** 다음 거래일 (월~금). 주말 건너뜀 */
    private static LocalDateTime nextTradingDay(LocalDate d) {
        while (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) {
            d = d.plusDays(1);
        }
        return d.atStartOfDay();
    }

    private LocalDateTime endTime(LocalDate d, Timeframe tf) {
        return tf.isIntraday() ? d.plusDays(1).atTime(9, 0) : d.plusDays(1).atStartOfDay();
    }

    private LocalDateTime nextBarTime(LocalDateTime t, Timeframe tf) {
        if (tf.isIntraday()) {
            LocalDateTime next = switch (tf) {
                case M1 -> t.plusMinutes(1);
                case M3 -> t.plusMinutes(3);
                case M5 -> t.plusMinutes(5);
                case M10 -> t.plusMinutes(10);
                case M15 -> t.plusMinutes(15);
                case M30 -> t.plusMinutes(30);
                case H1 -> t.plusHours(1);
                case H4 -> t.plusHours(4);
                default -> t.plusDays(1);
            };
            if (next.getHour() >= 15 && next.getMinute() >= 30) {
                next = next.toLocalDate().plusDays(1).atTime(9, 0);
            }
            return next;
        }
        return switch (tf) {
            case D1 -> nextTradingDay(t.toLocalDate().plusDays(1));
            case W1 -> t.plusWeeks(1);
            case MN1 -> t.plusMonths(1);
            case Y1 -> t.plusYears(1);
            default -> t.plusDays(1);
        };
    }
}
