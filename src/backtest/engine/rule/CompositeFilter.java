package backtest.engine.rule;

import backtest.engine.StrategyContext;

import java.util.List;

/**
 * 여러 Filter를 AND 또는 OR로 조합.
 */
public final class CompositeFilter implements Filter {

    private final List<Filter> filters;
    private final boolean andMode;

    public CompositeFilter(List<Filter> filters, boolean andMode) {
        this.filters = filters != null ? List.copyOf(filters) : List.of();
        this.andMode = andMode;
    }

    @Override
    public boolean allow(StrategyContext ctx) {
        if (filters.isEmpty()) return true;
        if (andMode) {
            for (Filter f : filters) {
                if (!f.allow(ctx)) return false;
            }
            return true;
        } else {
            for (Filter f : filters) {
                if (f.allow(ctx)) return true;
            }
            return false;
        }
    }
}
