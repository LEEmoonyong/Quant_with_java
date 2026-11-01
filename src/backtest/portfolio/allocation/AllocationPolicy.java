package backtest.portfolio.allocation;

import backtest.portfolio.Portfolio;

/**
 * 포지션 사이징 정책.
 */
public interface AllocationPolicy {

    /**
     * @param symbol    종목
     * @param price     현재가
     * @param portfolio 포트폴리오
     * @param ctx       배분 컨텍스트
     * @return 투자 금액 (원)
     */
    double allocate(String symbol, double price, Portfolio portfolio, AllocationContext ctx);
}
