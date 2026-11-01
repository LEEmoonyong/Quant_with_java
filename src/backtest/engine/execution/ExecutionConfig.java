package backtest.engine.execution;

/**
 * 체결 관련 설정 집합.
 * SlTpPriority, StopGapHandling, SlippageModel, VolumeFillModel.
 */
public record ExecutionConfig(
        SlTpPriority slTpPriority,
        StopGapHandling stopGapHandling,
        SlippageModel slippageModel,
        VolumeFillModel volumeFillModel
) {
    public ExecutionConfig {
        slTpPriority = slTpPriority != null ? slTpPriority : SlTpPriority.STOP_FIRST;
        stopGapHandling = stopGapHandling != null ? stopGapHandling : StopGapHandling.EXACT_PRICE;
    }

    /** 기존 동작 유지: SL우선, 정확가 체결, 고정 슬리피지, 단순 거래량 한도 */
    public static ExecutionConfig legacy(double slippageRate) {
        return new ExecutionConfig(
                SlTpPriority.STOP_FIRST,
                StopGapHandling.EXACT_PRICE,
                new FixedRateSlippage(slippageRate),
                VolumeFillModel.simple()
        );
    }

    /** 실전 반영: SL우선, 갭 불리 체결, 유동성별 슬리피지, 단순 거래량 한도 */
    public static ExecutionConfig realistic(double baseSlippageRate) {
        return new ExecutionConfig(
                SlTpPriority.STOP_FIRST,
                StopGapHandling.OPEN_OR_WORSE,
                LiquidityTierSlippage.defaultTiers(),
                VolumeFillModel.simple()
        );
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private SlTpPriority slTpPriority = SlTpPriority.STOP_FIRST;
        private StopGapHandling stopGapHandling = StopGapHandling.EXACT_PRICE;
        private SlippageModel slippageModel;
        private VolumeFillModel volumeFillModel = VolumeFillModel.simple();

        public Builder slTpPriority(SlTpPriority v) { slTpPriority = v; return this; }
        public Builder stopGapHandling(StopGapHandling v) { stopGapHandling = v; return this; }
        public Builder slippageModel(SlippageModel v) { slippageModel = v; return this; }
        public Builder volumeFillModel(VolumeFillModel v) { volumeFillModel = v; return this; }

        public ExecutionConfig build(double fallbackSlippageRate) {
            if (slippageModel == null) {
                slippageModel = new FixedRateSlippage(fallbackSlippageRate);
            }
            return new ExecutionConfig(slTpPriority, stopGapHandling, slippageModel, volumeFillModel);
        }
    }
}
