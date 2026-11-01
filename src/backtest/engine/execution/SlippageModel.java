package backtest.engine.execution;

import backtest.engine.Bar;

/**
 * 슬리피지 모델.
 */
public interface SlippageModel {

    /**
     * @param bar       체결 봉
     * @param isBuy     매수 여부
     * @param quantity  체결 수량
     * @param basePrice 기준 가격
     * @return 슬리피지 반영 체결가
     */
    double apply(Bar bar, boolean isBuy, double quantity, double basePrice);
}
