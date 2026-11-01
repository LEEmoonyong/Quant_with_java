package backtest.engine.regime;

import backtest.engine.Bar;
import backtest.engine.indicator.IndicatorService;

import java.util.List;

/**
 * IndicatorService를 RegimeDetectorInput.IndicatorSource로 변환.
 * 지표 캐시 재사용 가능.
 */
public final class IndicatorServiceAdapter implements RegimeDetectorInput.IndicatorSource {

    private final IndicatorService service;

    public IndicatorServiceAdapter(IndicatorService service) {
        this.service = service;
    }

    @Override
    public double smaAt(List<Bar> bars, int period, int index) {
        return service.smaAt(bars, period, index);
    }

    @Override
    public double emaAt(List<Bar> bars, int period, int index) {
        return service.emaAt(bars, period, index);
    }

    @Override
    public double atrAt(List<Bar> bars, int period, int index) {
        return service.atrAt(bars, period, index);
    }
}
