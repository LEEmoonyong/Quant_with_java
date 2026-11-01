package backtest.engine.indicator;

import backtest.TestFixtures;
import backtest.engine.Indicators;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

public class IndicatorServiceTest {

    @Test
    void SMA가_정확해야한다() {
        // given
        var bars = TestFixtures.createBarsFromCloses(1, 2, 3, 4, 5);
        IndicatorService svc = new IndicatorService();

        // when
        double sma3At3 = svc.smaAt(bars, 3, 3); // sma(bars,0..2)=2 at index 3? (series는 i-period..i-1)
        double sma3At4 = svc.smaAt(bars, 3, 4); // (2+3+4)/3 = 3

        // then
        assertThat(sma3At3).isCloseTo(2.0, within(1e-9)); // (1+2+3)/3
        assertThat(sma3At4).isCloseTo(3.0, within(1e-9)); // (2+3+4)/3
    }

    @Test
    void EMA가_정확해야한다() {
        // given
        var bars = TestFixtures.createBarsFromCloses(1, 2, 3, 4, 5);
        IndicatorService svc = new IndicatorService();

        // when
        double ema3At2 = svc.emaAt(bars, 3, 2); // 초기: SMA(1,2,3)=2
        double ema3At3 = svc.emaAt(bars, 3, 3); // k=0.5 => (4-2)*0.5+2 = 3

        // then
        assertThat(ema3At2).isCloseTo(2.0, within(1e-9));
        assertThat(ema3At3).isCloseTo(3.0, within(1e-9));
    }

    @Test
    void RSI가_상승장에서는_100이어야한다() {
        // given
        var bars = TestFixtures.createBarsFromCloses(1, 2, 3, 4, 5, 6, 7);
        IndicatorService svc = new IndicatorService();

        // when
        double rsi = svc.rsiAt(bars, 5, 6);

        // then
        assertThat(rsi).isEqualTo(100.0);
    }

    @Test
    void ATR이_정확해야한다() {
        // given
        // true range가 항상 2가 되도록 구성(high-low=2, prevClose 영향 없음)
        double[] o = {10, 10, 10, 10};
        double[] h = {11, 11, 11, 11};
        double[] l = {9, 9, 9, 9};
        double[] c = {10, 10, 10, 10};
        var bars = TestFixtures.createBarsFromOhlc(o, h, l, c);
        IndicatorService svc = new IndicatorService();

        // when
        double atr2At2 = svc.atrAt(bars, 2, 2);
        double atr2At3 = svc.atrAt(bars, 2, 3);

        // then
        assertThat(atr2At2).isCloseTo(2.0, within(1e-9));
        assertThat(atr2At3).isCloseTo(2.0, within(1e-9));
    }

    @Test
    void 볼린저밴드가_상수시계열에서는_상하단이_중앙과_같아야한다() {
        // given
        var bars = TestFixtures.createBarsFromCloses(10, 10, 10, 10, 10, 10);
        IndicatorService svc = new IndicatorService();

        // when
        Indicators.BbResult bb = svc.bollingerBands(bars, 5, 2.0);

        // then
        int i = 5; // period-1 이후
        assertThat(bb.middle()[i]).isCloseTo(10.0, within(1e-9));
        assertThat(bb.upper()[i]).isCloseTo(10.0, within(1e-9));
        assertThat(bb.lower()[i]).isCloseTo(10.0, within(1e-9));
    }

    @Test
    void MACD_배열_길이가_바수와_같아야한다() {
        // given
        var bars = TestFixtures.createBarsFromCloses(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        IndicatorService svc = new IndicatorService();

        // when
        Indicators.MacdResult m = svc.macd(bars, 3, 6, 2);

        // then
        assertThat(m.macdLine()).hasSize(bars.size());
        assertThat(m.signalLine()).hasSize(bars.size());
        assertThat(m.histogram()).hasSize(bars.size());
    }

    @Test
    void 인덱스가_범위를_벗어나면_SMA_EMA_ATR은_0_RSI는_50이어야한다() {
        // given
        var bars = TestFixtures.createBarsFromCloses(1, 2, 3);
        IndicatorService svc = new IndicatorService();

        // when / then
        assertThat(svc.smaAt(bars, 2, -1)).isEqualTo(0.0);
        assertThat(svc.emaAt(bars, 2, 999)).isEqualTo(0.0);
        assertThat(svc.atrAt(bars, 2, -1)).isEqualTo(0.0);
        assertThat(svc.rsiAt(bars, 2, 999)).isEqualTo(50.0);
    }
}

