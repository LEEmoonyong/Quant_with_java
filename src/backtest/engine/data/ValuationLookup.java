package backtest.engine.data;

import java.time.LocalDate;
import java.util.Map;

/**
 * 백테스트 중 특정 시점의 기업가치 지표를 조회한다.
 *
 * 지표는 가격에 의존하므로(PER = 주가 / EPS) 봉마다 값이 달라진다.
 * 이 덕분에 기업가치 조건을 <b>진입 타이밍</b> 규칙으로 쓸 수 있다.
 *
 * 재무 원천 데이터는 {@link FundamentalSeries}가 look-ahead를 차단한 상태로 제공한다.
 */
public final class ValuationLookup {

    /** 지원 지표 키 (프론트 valuationSchema와 동일 표기). */
    public static final String PER = "PER";
    public static final String EPS = "EPS";

    /** 재무 항목별 시계열. key 예: "DilutedEPS" */
    private final Map<String, FundamentalSeries> series;

    private ValuationLookup(Map<String, FundamentalSeries> series) {
        this.series = series != null ? Map.copyOf(series) : Map.of();
    }

    public static ValuationLookup of(Map<String, FundamentalSeries> series) {
        return new ValuationLookup(series);
    }

    public static ValuationLookup empty() {
        return new ValuationLookup(Map.of());
    }

    public boolean isEmpty() {
        return series.isEmpty();
    }

    /**
     * date 시점, 주가 price 기준의 지표 값.
     *
     * @return 계산 불가(데이터 없음/EPS 0 이하 등)면 null
     */
    public Double metric(String metricKey, LocalDate date, double price) {
        if (metricKey == null || date == null) return null;
        String key = metricKey.trim().toUpperCase();
        return switch (key) {
            case PER -> per(date, price);
            case EPS -> eps(date);
            default -> null;
        };
    }

    /** 해당 시점에 공시된 EPS(주당순이익). */
    public Double eps(LocalDate date) {
        FundamentalSeries s = series.get("DilutedEPS");
        return s != null ? s.valueAsOf(date) : null;
    }

    /**
     * PER = 주가 / EPS.
     * EPS가 0 이하(적자)면 PER은 의미가 없으므로 null을 반환한다.
     */
    public Double per(LocalDate date, double price) {
        Double eps = eps(date);
        if (eps == null || eps <= 0 || price <= 0) return null;
        return price / eps;
    }

    /** 지표를 계산할 수 있는 가장 이른 날짜. 데이터 없으면 null. */
    public LocalDate earliestAvailableDate() {
        FundamentalSeries s = series.get("DilutedEPS");
        return s != null ? s.earliestAvailableDate() : null;
    }
}
