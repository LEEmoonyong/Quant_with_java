package backtest.portfolio;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 멀티 종목 전략 인터페이스.
 */
public interface PortfolioStrategy {

    /**
     * 리밸런싱 주문 생성.
     */
    List<PortfolioOrder> generateRebalanceOrders(
            Portfolio portfolio,
            Map<String, Double> prices,
            LocalDate date,
            PortfolioConfig config,
            MultiAssetTimeSeries data
    );
}
