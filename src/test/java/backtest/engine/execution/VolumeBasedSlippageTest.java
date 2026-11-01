package backtest.engine.execution;

import backtest.TestFixtures;
import backtest.engine.Bar;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

public class VolumeBasedSlippageTest {

    @Test
    void 거래량이_0이면_기준가를_그대로_반환해야한다() {
        // given
        Bar bar = new Bar(TestFixtures.baseTime(), 100, 100, 100, 100, 0);
        VolumeBasedSlippage s = new VolumeBasedSlippage(0.01, 0.1);

        // when
        double buy = s.apply(bar, true, 1000, 100.0);
        double sell = s.apply(bar, false, 1000, 100.0);

        // then
        assertThat(buy).isEqualTo(100.0);
        assertThat(sell).isEqualTo(100.0);
    }

    @Test
    void 주문량이_클수록_슬리피지가_증가해야한다() {
        // given
        Bar bar = new Bar(TestFixtures.baseTime(), 100, 100, 100, 100, 1000);
        VolumeBasedSlippage s = new VolumeBasedSlippage(0.01, 0.1); // base 1% + 0.1 * min(qty/vol,1)

        // when
        double buySmall = s.apply(bar, true, 10, 100.0);     // ratio=0.01 => slip=0.011
        double buyBig = s.apply(bar, true, 1000, 100.0);    // ratio=1 => slip=0.11
        double sellBig = s.apply(bar, false, 1000, 100.0);

        // then
        assertThat(buySmall).isCloseTo(100.0 * (1 + 0.011), within(1e-9));
        assertThat(buyBig).isCloseTo(100.0 * (1 + 0.11), within(1e-9));
        assertThat(sellBig).isCloseTo(100.0 * (1 - 0.11), within(1e-9));
        assertThat(buyBig).isGreaterThan(buySmall);
    }
}

