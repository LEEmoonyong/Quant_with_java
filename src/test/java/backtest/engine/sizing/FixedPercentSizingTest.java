package backtest.engine.sizing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

public class FixedPercentSizingTest {

    @Test
    void 비율기반_수량계산이_정확해야한다() {
        // given
        FixedPercentSizing s = FixedPercentSizing.of(0.5);
        PositionSizingContext ctx = PositionSizingContext.builder()
                .fillPrice(10.0)
                .cash(1000.0)
                .equity(1000.0)
                .build();

        // when
        double qty = s.calculateQuantity(ctx);

        // then
        assertThat(qty).isEqualTo(50.0); // floor((1000*0.5)/10)
    }

    @Test
    void 현금이나_가격이_0이하면_0을_반환해야한다() {
        // given
        FixedPercentSizing s = FixedPercentSizing.of(0.5);

        // when / then
        assertThat(s.calculateQuantity(PositionSizingContext.builder().fillPrice(0).cash(1000).equity(1000).build())).isEqualTo(0);
        assertThat(s.calculateQuantity(PositionSizingContext.builder().fillPrice(10).cash(0).equity(1000).build())).isEqualTo(0);
    }
}

