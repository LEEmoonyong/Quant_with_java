package backtest.service.data;

import backtest.engine.Bar;
import backtest.engine.data.Timeframe;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/**
 * 시장 데이터 제공자 플러그인.
 * SampleProvider, YahooFinanceProvider, AlphaVantageProvider 등 구현 가능.
 * 백테스트와 차트는 반드시 동일한 원천 시세를 사용하도록 single source of truth 유지.
 */
public interface MarketDataProvider {

    /** Provider 식별자 */
    String id();

    /**
     * 우선순위. 낮을수록 먼저 시도.
     * 실시간 API Provider = 10, SampleProvider = 900 (폴백용).
     */
    default int priority() {
        return 500;
    }

    /** 가격 모드: RAW / SPLIT_ADJUSTED / SYNTHETIC 등 */
    default CandlePriceMode priceMode() {
        return CandlePriceMode.RAW;
    }

    /** 지원하는 timeframe 목록 (null 반환 시 전체 지원) */
    default List<Timeframe> supportedTimeframes() {
        return Arrays.asList(Timeframe.values());
    }

    /** 해당 symbol+timeframe 조합을 직접 제공 가능한지 */
    default boolean supports(String symbol, Timeframe timeframe) {
        List<Timeframe> list = supportedTimeframes();
        return list == null || list.isEmpty() || list.contains(timeframe);
    }

    /**
     * symbol + timeframe + start + end 기준 bars 로드.
     * @return 비어있으면 데이터 없음, null이면 provider에서 처리 불가
     */
    List<Bar> load(String symbol, Timeframe timeframe, LocalDate start, LocalDate end);
}
