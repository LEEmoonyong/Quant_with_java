package backtest.engine.strategy;

import backtest.engine.rule.*;
import backtest.engine.order.OrderGenerator;
import backtest.engine.signal.CompositeSignalGenerator;
import backtest.engine.signal.SignalGenerator;

import java.util.Collections;
import java.util.List;

/**
 * 전략 정의.
 * EntryRule, ExitRule, Filter, RiskManager를 조합해 하나의 전략을 정의한다.
 * 빌더 패턴으로 조합 가능하며, 파라미터화된 전략 구조를 지원한다.
 */
public final class StrategyDefinition {

    private final String name;
    private final EntryRule entryRule;
    private final ExitRule exitRule;
    private final List<Filter> filters;
    private final RiskManager riskManager;
    private final OrderGenerator orderGenerator;

    private StrategyDefinition(Builder builder) {
        this.name = builder.name != null ? builder.name : "UnnamedStrategy";
        this.entryRule = builder.entryRule;
        this.exitRule = builder.exitRule;
        this.filters = builder.filters != null ? List.copyOf(builder.filters) : Collections.emptyList();
        this.riskManager = builder.riskManager;
        this.orderGenerator = builder.orderGenerator != null ? builder.orderGenerator : OrderGenerator.defaultGenerator();
    }

    public String name() { return name; }
    public EntryRule entryRule() { return entryRule; }
    public ExitRule exitRule() { return exitRule; }
    public List<Filter> filters() { return filters; }
    public RiskManager riskManager() { return riskManager; }
    public OrderGenerator orderGenerator() { return orderGenerator; }

    /**
     * 이 정의로부터 SignalGenerator를 생성한다.
     */
    public SignalGenerator toSignalGenerator() {
        return new CompositeSignalGenerator(this);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String name;
        private EntryRule entryRule;
        private ExitRule exitRule;
        private List<Filter> filters;
        private RiskManager riskManager;
        private OrderGenerator orderGenerator;

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder entryRule(EntryRule entryRule) {
            this.entryRule = entryRule;
            return this;
        }

        public Builder exitRule(ExitRule exitRule) {
            this.exitRule = exitRule;
            return this;
        }

        public Builder filter(Filter filter) {
            if (this.filters == null) this.filters = new java.util.ArrayList<>();
            this.filters.add(filter);
            return this;
        }

        public Builder filters(List<Filter> filters) {
            this.filters = filters != null ? new java.util.ArrayList<>(filters) : new java.util.ArrayList<>();
            return this;
        }

        public Builder riskManager(RiskManager riskManager) {
            this.riskManager = riskManager;
            return this;
        }

        public Builder orderGenerator(OrderGenerator orderGenerator) {
            this.orderGenerator = orderGenerator;
            return this;
        }

        public StrategyDefinition build() {
            if (entryRule == null) throw new IllegalArgumentException("entryRule은 필수입니다.");
            if (exitRule == null) throw new IllegalArgumentException("exitRule은 필수입니다.");
            return new StrategyDefinition(this);
        }
    }
}
