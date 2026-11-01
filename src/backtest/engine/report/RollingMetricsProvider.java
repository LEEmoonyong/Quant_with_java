package backtest.engine.report;

import java.util.List;

/**
 * 롤링 성과 지표 계산 확장 포인트.
 * Rolling Sharpe, Rolling Drawdown 등 시계열 지표 제공.
 */
public interface RollingMetricsProvider {

    /**
     * 롤링 샤프 비율 시계열.
     *
     * @param equityCurve 자산 곡선
     * @param window      윈도우 크기 (봉 수)
     * @return 인덱스 i = window+i 시점의 롤링 샤프 (길이 = equityCurve.size() - window - 1)
     */
    List<Double> rollingSharpe(List<Double> equityCurve, int window);

    /**
     * 롤링 최대 낙폭 시계열.
     *
     * @param equityCurve 자산 곡선
     * @param window      윈도우 크기 (봉 수)
     * @return 인덱스 i = window+i 시점까지의 윈도우 내 최대 낙폭(%)
     */
    List<Double> rollingDrawdown(List<Double> equityCurve, int window);

    /**
     * 기본 구현체 반환.
     */
    static RollingMetricsProvider defaultProvider() {
        return new DefaultRollingMetricsProvider();
    }
}
