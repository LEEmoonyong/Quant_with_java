package backtest.engine.regime;

import backtest.engine.Bar;
import backtest.engine.risk.MarketRegime;

import java.util.List;

/**
 * 시장 레짐 감지 인터페이스.
 * MA slope, volatility, benchmark trend, breadth 등으로 레짐 분류.
 */
@FunctionalInterface
public interface RegimeDetector {

    /**
     * 현재 인덱스 기준 시장 레짐 반환.
     *
     * @param bars         시계열 데이터
     * @param currentIndex 현재 바 인덱스
     * @param input        선택적 입력 (벤치마크, breadth 등). null이면 기본값 사용
     * @return 시장 레짐
     */
    MarketRegime detect(List<Bar> bars, int currentIndex, RegimeDetectorInput input);

    default MarketRegime detect(List<Bar> bars, int currentIndex) {
        return detect(bars, currentIndex, RegimeDetectorInput.empty());
    }
}
