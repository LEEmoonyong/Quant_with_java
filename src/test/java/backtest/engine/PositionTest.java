package backtest.engine;

import backtest.TestFixtures;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

public class PositionTest {

    @Test
    void 생성자에서_수량과_진입가가_0이하면_예외가_발생해야한다() {
        // given
        var t = TestFixtures.baseTime();
        var order = new Order(Order.OrderType.BUY, 1, 100, 100, 0, t, false);

        // when / then
        assertThatThrownBy(() -> new Position(PositionSide.LONG, 0, 100, t, order, null, null, -1, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Position(PositionSide.LONG, 1, 0, t, order, null, null, -1, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 롱_미실현손익이_현재가에_따라_정확해야한다() {
        // given
        Position p = TestFixtures.longPosition(10, 100);

        // when
        double pnlUp = p.getUnrealizedPnL(110);
        double pnlDown = p.getUnrealizedPnL(90);

        // then
        assertThat(pnlUp).isEqualTo(100);
        assertThat(pnlDown).isEqualTo(-100);
    }

    @Test
    void 숏_미실현손익이_현재가에_따라_정확해야한다() {
        // given
        Position p = TestFixtures.shortPosition(10, 100);

        // when
        double pnlUp = p.getUnrealizedPnL(110);
        double pnlDown = p.getUnrealizedPnL(90);

        // then
        assertThat(pnlUp).isEqualTo(-100);
        assertThat(pnlDown).isEqualTo(100);
    }

    @Test
    void 차입비용을_반영한_미실현손익이_감소해야한다() {
        // given
        Position p = TestFixtures.longPosition(10, 100);
        p.addBorrowFee(12.34);

        // when
        double net = p.getUnrealizedPnLNetOfBorrowFee(110);

        // then
        assertThat(net).isCloseTo(100 - 12.34, within(1e-9));
    }

    @Test
    void 롱에서_updateBar가_MFE_MAE_및_트레일링스탑을_갱신해야한다() {
        // given
        var t = TestFixtures.baseTime();
        var entry = new Order(Order.OrderType.BUY, 1, 100, 100, 0, t, false);
        Position p = new Position(PositionSide.LONG, 1, 100, t, entry, null, null, 0, 0.10);

        // when
        p.updateBar(120, 95);  // 최고 120, 최저 95
        double mfe = p.getMfePct();
        double mae = p.getMaePct();
        Double ts = p.getTrailingStopPrice();

        // then
        assertThat(mfe).isCloseTo(20.0, within(1e-9));
        assertThat(mae).isCloseTo(-5.0, within(1e-9));
        assertThat(ts).isCloseTo(120 * (1 - 0.10), within(1e-9)); // 108
        assertThat(p.isTrailingStopHit(107.9, 200)).isTrue();
        assertThat(p.isTrailingStopHit(108.1, 200)).isFalse();
    }

    @Test
    void 숏에서_updateBar가_MFE_MAE_및_트레일링스탑을_갱신해야한다() {
        // given
        var t = TestFixtures.baseTime();
        var entry = new Order(Order.OrderType.SELL, 1, 100, 100, 0, t, true);
        Position p = new Position(PositionSide.SHORT, 1, 100, t, entry, null, null, 0, 0.10);

        // when
        p.updateBar(115, 80);  // 숏에 유리한 최저 80
        double mfe = p.getMfePct();
        double mae = p.getMaePct();
        Double ts = p.getTrailingStopPrice();

        // then
        assertThat(mfe).isCloseTo(20.0, within(1e-9));  // (100-80)/100*100
        assertThat(mae).isCloseTo(-15.0, within(1e-9)); // (100-115)/100*100
        assertThat(ts).isCloseTo(80 * (1 + 0.10), within(1e-9));  // 88
        assertThat(p.isTrailingStopHit(0, 88.0)).isTrue();
        assertThat(p.isTrailingStopHit(0, 87.9)).isFalse();
    }
}

