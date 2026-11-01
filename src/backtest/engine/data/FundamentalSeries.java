package backtest.engine.data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 종목 하나의 재무 시계열. 보고 시점(asOfDate)별 EPS 등을 담는다.
 *
 * Look-ahead bias 방지: {@link #valueAsOf(LocalDate)}는 해당 시점까지 <b>이미 보고된</b>
 * 값만 반환한다. 아직 발표되지 않은 미래 실적은 절대 노출하지 않는다.
 *
 * 실적 발표는 결산일(asOfDate)보다 늦게 공시되므로, 결산일에 REPORT_LAG_DAYS를 더한
 * 시점부터 사용 가능한 것으로 간주해 보수적으로 처리한다.
 */
public final class FundamentalSeries {

    /** 결산일 이후 실제 공시까지 걸리는 보수적 지연일수. */
    public static final int REPORT_LAG_DAYS = 45;

    /** asOfDate 오름차순 정렬된 관측치. */
    private final List<Point> points;

    public record Point(LocalDate asOfDate, double value) {
        /** 이 값이 시장에 공개된 것으로 간주하는 시점. */
        public LocalDate availableFrom() {
            return asOfDate.plusDays(REPORT_LAG_DAYS);
        }
    }

    private FundamentalSeries(List<Point> points) {
        this.points = List.copyOf(points);
    }

    public static FundamentalSeries of(List<Point> points) {
        if (points == null || points.isEmpty()) return empty();
        List<Point> sorted = new ArrayList<>(points);
        sorted.sort((a, b) -> a.asOfDate().compareTo(b.asOfDate()));
        return new FundamentalSeries(sorted);
    }

    public static FundamentalSeries empty() {
        return new FundamentalSeries(List.of());
    }

    public boolean isEmpty() {
        return points.isEmpty();
    }

    public List<Point> points() {
        return points;
    }

    /**
     * date 시점에 사용 가능한 가장 최근 값.
     * 아직 공시되지 않았거나 데이터가 없으면 null.
     */
    public Double valueAsOf(LocalDate date) {
        if (date == null || points.isEmpty()) return null;
        Double latest = null;
        for (Point p : points) {
            if (!p.availableFrom().isAfter(date)) {
                latest = p.value();
            } else {
                break;  // asOfDate 오름차순이므로 이후는 모두 미래
            }
        }
        return latest;
    }

    /** 데이터가 실제로 적용 가능한 가장 이른 날짜(첫 공시일). 없으면 null. */
    public LocalDate earliestAvailableDate() {
        return points.isEmpty() ? null : points.get(0).availableFrom();
    }
}
