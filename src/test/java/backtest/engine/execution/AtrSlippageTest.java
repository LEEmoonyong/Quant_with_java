package backtest.engine.execution;

import backtest.TestFixtures;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

public class AtrSlippageTest {

    @Test
    void 데이터가_부족하면_ATR슬리피지는_기준가를_그대로_반환해야한다() {
        // given
        var bars = TestFixtures.createBarsFromCloses(100, 100, 100);
        AtrSlippage s = new AtrSlippage(0.5);

        // when
        double buy = s.apply(bars, 2, true, 100.0, 14);
        double sell = s.apply(bars, 2, false, 100.0, 14);

        // then
        assertThat(buy).isEqualTo(100.0);
        assertThat(sell).isEqualTo(100.0);
    }

    @Test
    void ATR이_양수이면_매수는_상승_매도는_하락해야한다() {
        // given
        // TR=2가 되도록 구성 -> ATR=2 (period=2)
        double[] o = {10, 10, 10, 10};
        double[] h = {11, 11, 11, 11};
        double[] l = {9, 9, 9, 9};
        double[] c = {10, 10, 10, 10};
        var bars = TestFixtures.createBarsFromOhlc(o, h, l, c);

        AtrSlippage s = new AtrSlippage(0.5);
        int atrPeriod = 2;
        int idx = 3;
        double basePrice = 100.0;

        // when
        double buy = s.apply(bars, idx, true, basePrice, atrPeriod);
        double sell = s.apply(bars, idx, false, basePrice, atrPeriod);

        // then
        // slippage = atr * mult / base = 2*0.5/100 = 0.01
        assertThat(buy).isCloseTo(101.0, within(1e-9));
        assertThat(sell).isCloseTo(99.0, within(1e-9));
    }
}

