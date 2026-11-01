package backtest.engine;

import backtest.engine.margin.MarginAccount;
import backtest.engine.Position;
import backtest.engine.PositionSide;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Equity 계산 검증.
 * MarginAccount.getEquity가 cash + position market value를 올바르게 반환하는지 확인.
 * 실행: mvn exec:java -Dexec.mainClass="backtest.engine.EquityCalculationVerification"
 */
public final class EquityCalculationVerification {

    public static void main(String[] args) {
        verifyLongEquity();
        verifyShortEquity();
        verifyNoPosition();
        System.out.println("All equity verification tests passed.");
    }

    /** 롱: equity = cash + qty * currentPrice */
    private static void verifyLongEquity() {
        MarginAccount margin = new MarginAccount(10_000, 1, 0.5, 0.1);
        margin.deductCash(1_001); // 10주 @ 100 + 수수료 1
        Order entryOrder = new Order(Order.OrderType.BUY, 10, 100, 100, 1, LocalDateTime.now(), false);
        Position pos = new Position(PositionSide.LONG, 10, 100, LocalDateTime.now(), entryOrder, null, null);

        double equity = margin.getEquity(List.of(pos), 105);
        // cash = 10000 - 1001 = 8999, position value = 10 * 105 = 1050
        // equity = 8999 + 1050 = 10049
        double expected = 8_999 + 10 * 105;
        assertNear(equity, expected, 0.01, "Long equity at 105");
    }

    /** 숏: equity = cash - qty * currentPrice - borrowFee */
    private static void verifyShortEquity() {
        MarginAccount margin = new MarginAccount(10_000, 1, 0.5, 0.1);
        margin.addCash(999); // 10주 @ 100 - 수수료 1
        Order entryOrder = new Order(Order.OrderType.SELL, 10, 100, 100, 1, LocalDateTime.now(), true);
        Position pos = new Position(PositionSide.SHORT, 10, 100, LocalDateTime.now(), entryOrder, null, null);
        pos.addBorrowFee(5);

        double equity = margin.getEquity(List.of(pos), 95);
        // cash = 10000 + 999 = 10999, short liability = 10*95 = 950, borrowFee = 5
        // equity = 10999 - 950 - 5 = 10044
        double expected = 10_999 - 10 * 95 - 5;
        assertNear(equity, expected, 0.01, "Short equity at 95");
    }

    /** 포지션 없음: equity = cash */
    private static void verifyNoPosition() {
        MarginAccount margin = new MarginAccount(5_000, 1, 0.5, 0.1);
        double equity = margin.getEquity(List.of(), 100);
        assertNear(equity, 5_000, 0.01, "No position equity");
    }

    private static void assertNear(double actual, double expected, double tol, String msg) {
        if (Math.abs(actual - expected) > tol) {
            throw new AssertionError(msg + ": expected " + expected + " but got " + actual);
        }
    }
}
