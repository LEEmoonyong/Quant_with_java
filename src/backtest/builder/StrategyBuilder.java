package backtest.builder;

import backtest.engine.ComposedStrategy;
import backtest.engine.Strategy;
import backtest.engine.rule.EntryRule;
import backtest.engine.rule.ExitRule;
import backtest.engine.rule.Filter;
import backtest.api.service.RuleEngine;

import java.util.ArrayList;
import java.util.List;

/**
 * UserStrategyDefinition → Strategy 변환.
 * entryRuleGroups/exitRuleGroups가 있으면 그룹 간 OR, 그룹 내 AND로 조합.
 */
public final class StrategyBuilder {

    private StrategyBuilder() {}

    public static Strategy fromDefinition(UserStrategyDefinition def) {
        if (def == null) throw new IllegalArgumentException("전략 정의가 없습니다.");

        EntryRule entry = def.hasEntryRuleGroups()
                ? buildEntryFromGroups(def.entryRuleGroups())
                : RuleEngine.buildEntryRule(def.entryRules(), def.entryCombine());
        ExitRule exit = def.hasExitRuleGroups()
                ? buildExitFromGroups(def.exitRuleGroups())
                : RuleEngine.buildExitRule(def.exitRules(), def.exitCombine());
        Filter filter = RuleEngine.buildFilter(def.filters(), def.filterCombine());

        // Rule은 선택 사항이다. 없으면 기업가치/유니버스 조건으로 선별된 종목을
        // 조건 없이 매수하고(AlwaysEntryRule) 규칙으로는 청산하지 않는다(NeverExitRule).
        // 손절·익절·트레일링스탑은 리스크 설정으로 그대로 적용된다.
        if (entry == null) entry = backtest.engine.rule.AlwaysEntryRule.INSTANCE;
        if (exit == null) exit = backtest.engine.rule.NeverExitRule.INSTANCE;

        var builder = ComposedStrategy.builder()
                .entryRule(entry)
                .exitRule(exit)
                .stopLossPct(def.stopLossPct() / 100.0)
                .takeProfitPct(def.takeProfitPct() / 100.0)
                .trailingStopPct(def.trailingStopPct() / 100.0)
                .name(def.name());

        if (filter != null) builder.filter(filter);

        return builder.build();
    }

    /** 그룹 간 OR, 그룹 내 AND */
    private static EntryRule buildEntryFromGroups(List<RuleGroup> groups) {
        if (groups == null || groups.isEmpty()) return null;
        List<EntryRule> groupRules = new ArrayList<>();
        for (RuleGroup g : groups) {
            if (!g.isEnabled() || g.conditions() == null || g.conditions().isEmpty()) continue;
            EntryRule r = RuleEngine.buildEntryRule(g.conditions(), RuleCombineMode.AND);
            if (r != null) groupRules.add(r);
        }
        if (groupRules.isEmpty()) return null;
        if (groupRules.size() == 1) return groupRules.get(0);
        return new backtest.engine.rule.CompositeEntryRule(groupRules, false);
    }

    private static ExitRule buildExitFromGroups(List<RuleGroup> groups) {
        if (groups == null || groups.isEmpty()) return null;
        List<ExitRule> groupRules = new ArrayList<>();
        for (RuleGroup g : groups) {
            if (!g.isEnabled() || g.conditions() == null || g.conditions().isEmpty()) continue;
            ExitRule r = RuleEngine.buildExitRule(g.conditions(), RuleCombineMode.AND);
            if (r != null) groupRules.add(r);
        }
        if (groupRules.isEmpty()) return null;
        if (groupRules.size() == 1) return groupRules.get(0);
        return new backtest.engine.rule.OrExitRule(groupRules);
    }
}
