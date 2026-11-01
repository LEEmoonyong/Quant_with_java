package backtest.engine.sizing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

public class KellySizingTest {

    @Test
    void KellySizing은_현재_FixedPercentSizing으로_위임해야한다() {
        // given
        KellySizing s = KellySizing.of(0.8, 0.5);
        PositionSizingContext ctx = PositionSizingContext.builder()
                .fillPrice(10.0)
                .cash(1000.0)
                .equity(1000.0)
                .build();

        // when
        double qty = s.calculateQuantity(ctx);

        // then
        assertThat(qty).isEqualTo(80.0); // floor((1000*0.8)/10)
    }

    @Test
    void 생성자_입력값이_범위를_벗어나면_예외가_발생해야한다() {
        // given / when / then
        assertThatThrownBy(() -> KellySizing.of(0, 0.5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> KellySizing.of(1.1, 0.5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> KellySizing.of(0.9, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> KellySizing.of(0.9, 1.1)).isInstanceOf(IllegalArgumentException.class);
    }
}

