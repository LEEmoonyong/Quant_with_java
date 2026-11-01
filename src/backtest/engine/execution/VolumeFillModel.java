package backtest.engine.execution;

import backtest.engine.Bar;

/**
 * 봉 거래량 대비 체결 가능 수량 제한 모델.
 * volume participation을 현실적으로 반영.
 */
public interface VolumeFillModel {

    /**
     * @param bar           체결 봉
     * @param requestedQty  요청 수량
     * @param volumeLimitPct 봉 거래량의 최대 N%까지 참여 (0~1)
     * @return 실제 체결 가능 수량 (requestedQty 이하)
     */
    double fillableQuantity(Bar bar, double requestedQty, double volumeLimitPct);

    /** 기존 동작: min(requestedQty, volume * volumeLimitPct) */
    static VolumeFillModel simple() {
        return new SimpleVolumeFill();
    }
}
