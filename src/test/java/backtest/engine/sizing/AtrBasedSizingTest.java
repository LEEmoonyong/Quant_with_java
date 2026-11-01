package backtest.engine.sizing;

import backtest.TestFixtures;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

public class AtrBasedSizingTest {

    @Test
    void ATR데이터가_부족하면_0을_반환해야한다() {
        // given
        AtrBasedSizing s = AtrBasedSizing.of(0.01, 2.0, 14);
        var bars = TestFixtures.createBarsFromCloses(100, 100, 100);
        PositionSizingContext ctx = PositionSizingContext.builder()
                .bars(bars)
                .barIndex(2)
                .fillPrice(100)
                .cash(10000)
                .equity(10000)
                .build();

        // when
        double qty = s.calculateQuantity(ctx);

        // then
        assertThat(qty).isEqualTo(0.0);
    }

    @Test
    void ATR기반_수량계산이_리스크한도와_자본한도를_반영해야한다() {
        // given
        // ATR=2(period=2), riskPerShare=atr*mult=4
        // equity=10000, riskPct=1% => riskAmount=100
        // qty=100/4=25
        double[] o = {10, 10, 10, 10};
        double[] h = {11, 11, 11, 11};
        double[] l = {9, 9, 9, 9};
        double[] c = {10, 10, 10, 10};
        var bars = TestFixtures.createBarsFromOhlc(o, h, l, c);

        AtrBasedSizing s = AtrBasedSizing.of(0.01, 2.0, 2);
        PositionSizingContext ctx = PositionSizingContext.builder()
                .bars(bars)
                .barIndex(3)
                .fillPrice(10.0)
                .cash(10_000.0)
                .equity(10_000.0)
                .maxLossPctPerAccount(0.5)
                .build();

        // when
        double qty = s.calculateQuantity(ctx);

        // then
        assertThat(qty).isEqualTo(25.0);
    }
}

