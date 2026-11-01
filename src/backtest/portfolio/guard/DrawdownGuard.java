package backtest.portfolio.guard;

/**
 * 최대 낙폭 시 거래 중단.
 */
public class DrawdownGuard {

    private final double maxDrawdownPct;
    private boolean triggered = false;

    public DrawdownGuard(double maxDrawdownPct) {
        this.maxDrawdownPct = maxDrawdownPct;
    }

    public boolean isTriggered(double currentEquity, double peakEquity) {
        if (triggered) return true;
        if (peakEquity <= 0) return false;
        double drawdownPct = (peakEquity - currentEquity) / peakEquity * 100.0;
        if (drawdownPct >= maxDrawdownPct) {
            triggered = true;
            return true;
        }
        return false;
    }

    public void reset() { triggered = false; }
}
