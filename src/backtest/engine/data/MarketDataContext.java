package backtest.engine.data;

import backtest.engine.Bar;
import backtest.engine.BarMetadata;
import backtest.engine.data.MissingDataGap.GapHandling;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 시장 데이터 통합 컨텍스트.
 * Bar + CorporateAction + MarketEvent + MissingDataGap 제공.
 */
public class MarketDataContext {

    private final List<Bar> bars;
    private final List<CorporateAction> corporateActions;
    private final List<MarketEvent> marketEvents;
    private final List<MissingDataGap> gaps;
    private final String symbol;
    private final Map<Integer, List<CorporateAction>> actionsByBarIndex = new HashMap<>();
    private final Map<Integer, List<MarketEvent>> eventsByBarIndex = new HashMap<>();

    public MarketDataContext(List<Bar> bars, String symbol,
                             List<CorporateAction> corporateActions,
                             List<MarketEvent> marketEvents,
                             List<MissingDataGap> gaps) {
        this.bars = bars != null ? List.copyOf(bars) : List.of();
        this.symbol = symbol != null ? symbol : "";
        this.corporateActions = corporateActions != null ? List.copyOf(corporateActions) : List.of();
        this.marketEvents = marketEvents != null ? List.copyOf(marketEvents) : List.of();
        this.gaps = gaps != null ? List.copyOf(gaps) : List.of();
        buildIndex();
    }

    public static Builder builder() {
        return new Builder();
    }

    private void buildIndex() {
        for (int i = 0; i < bars.size(); i++) {
            Bar bar = bars.get(i);
            LocalDateTime ts = bar.timestamp();
            LocalDateTime prevTs = i > 0 ? bars.get(i - 1).timestamp() : ts.minusDays(1);
            List<CorporateAction> ca = corporateActions.stream()
                    .filter(a -> !a.effectiveDate().isBefore(prevTs) && !a.effectiveDate().isAfter(ts))
                    .collect(Collectors.toList());
            if (!ca.isEmpty()) actionsByBarIndex.put(i, ca);

            List<MarketEvent> me = marketEvents.stream()
                    .filter(e -> !e.effectiveDate().isBefore(prevTs) && !e.effectiveDate().isAfter(ts))
                    .collect(Collectors.toList());
            if (!me.isEmpty()) eventsByBarIndex.put(i, me);
        }
    }

    public List<Bar> bars() { return bars; }
    public String symbol() { return symbol; }
    public List<CorporateAction> corporateActions() { return corporateActions; }
    public List<MarketEvent> marketEvents() { return marketEvents; }
    public List<MissingDataGap> gaps() { return gaps; }

    public List<CorporateAction> corporateActionsAt(int barIndex) {
        return actionsByBarIndex.getOrDefault(barIndex, List.of());
    }

    public List<MarketEvent> marketEventsAt(int barIndex) {
        return eventsByBarIndex.getOrDefault(barIndex, List.of());
    }

    public Optional<CorporateAction.Dividend> dividendAt(int barIndex) {
        return corporateActionsAt(barIndex).stream()
                .filter(ca -> ca instanceof CorporateAction.Dividend)
                .map(ca -> (CorporateAction.Dividend) ca)
                .findFirst();
    }

    public Optional<CorporateAction.StockSplit> splitAt(int barIndex) {
        return corporateActionsAt(barIndex).stream()
                .filter(ca -> ca instanceof CorporateAction.StockSplit)
                .map(ca -> (CorporateAction.StockSplit) ca)
                .findFirst();
    }

    public boolean isHaltedAt(int barIndex) {
        if (barIndex < 0 || barIndex >= bars.size()) return false;
        Bar bar = bars.get(barIndex);
        return marketEvents.stream()
                .filter(e -> e instanceof MarketEvent.TradingHalt)
                .map(e -> (MarketEvent.TradingHalt) e)
                .anyMatch(h -> !bar.timestamp().isBefore(h.startTime())
                        && (h.endTime() == null || !bar.timestamp().isAfter(h.endTime())));
    }

    public boolean isDelistingBar(int barIndex) {
        return marketEventsAt(barIndex).stream()
                .anyMatch(e -> e instanceof MarketEvent.Delisting);
    }

    public Optional<MarketEvent.SymbolChange> symbolChangeAt(int barIndex) {
        return marketEventsAt(barIndex).stream()
                .filter(e -> e instanceof MarketEvent.SymbolChange)
                .map(e -> (MarketEvent.SymbolChange) e)
                .findFirst();
    }

    public boolean isInGap(int barIndex) {
        return gaps.stream()
                .anyMatch(g -> barIndex >= g.startBarIndex() && barIndex <= g.endBarIndex()
                        && g.startBarIndex() >= 0);
    }

    /**
     * 기존 엔진용 BarMetadata 리스트 생성. Delisting 이벤트 기준.
     */
    public List<BarMetadata> toBarMetadataList() {
        List<BarMetadata> list = new ArrayList<>();
        for (int i = 0; i < bars.size(); i++) {
            boolean isLast = isDelistingBar(i);
            LocalDateTime delistDate = null;
            for (MarketEvent e : marketEventsAt(i)) {
                if (e instanceof MarketEvent.Delisting d) {
                    delistDate = d.delistDate();
                    break;
                }
            }
            list.add(new BarMetadata(symbol, isLast, isLast, delistDate));
        }
        return list;
    }

    /**
     * 결측 처리된 바 시퀀스 반환.
     */
    public List<Bar> resolvedBars(GapHandling defaultHandling) {
        if (gaps.isEmpty()) return bars;
        List<Bar> result = new ArrayList<>(bars);
        Set<Integer> toSkip = new HashSet<>();
        for (MissingDataGap gap : gaps) {
            if (gap.startBarIndex() < 0) continue;
            var handling = gap.handling() != null ? gap.handling() : defaultHandling;
            switch (handling) {
                case SKIP_BARS -> {
                    for (int i = gap.startBarIndex(); i <= Math.min(gap.endBarIndex(), result.size() - 1); i++) {
                        toSkip.add(i);
                    }
                }
                case FILL_PREVIOUS_CLOSE -> {
                    double prevClose = gap.startBarIndex() > 0 ? bars.get(gap.startBarIndex() - 1).close() : bars.get(0).close();
                    for (int i = gap.startBarIndex(); i <= Math.min(gap.endBarIndex(), result.size() - 1); i++) {
                        Bar b = bars.get(i);
                        result.set(i, new Bar(b.timestamp(), prevClose, prevClose, prevClose, prevClose, 0));
                    }
                }
                case INTERPOLATE -> {
                    if (gap.startBarIndex() > 0 && gap.endBarIndex() + 1 < bars.size()) {
                        double p0 = bars.get(gap.startBarIndex() - 1).close();
                        double p1 = bars.get(gap.endBarIndex() + 1).close();
                        int n = gap.endBarIndex() - gap.startBarIndex() + 1;
                        for (int j = 0; j <= n && gap.startBarIndex() + j < result.size(); j++) {
                            double frac = (double) (j + 1) / (n + 2);
                            double c = p0 + (p1 - p0) * frac;
                            Bar b = bars.get(gap.startBarIndex() + j);
                            result.set(gap.startBarIndex() + j, new Bar(b.timestamp(), c, c, c, c, 0));
                        }
                    }
                }
            }
        }
        if (toSkip.isEmpty()) return result;
        List<Bar> out = new ArrayList<>();
        for (int i = 0; i < result.size(); i++) {
            if (!toSkip.contains(i)) out.add(result.get(i));
        }
        return out;
    }

    /** SKIP_BARS 없이 FILL/INTERPOLATE만 적용. */
    public List<Bar> resolvedBarsExcludingSkips(GapHandling defaultHandling) {
        if (gaps.isEmpty()) return bars;
        List<Bar> result = new ArrayList<>(bars);
        for (MissingDataGap gap : gaps) {
            if (gap.startBarIndex() < 0 || gap.handling() == GapHandling.SKIP_BARS) continue;
            var handling = gap.handling();
            if (handling == GapHandling.FILL_PREVIOUS_CLOSE) {
                double prevClose = gap.startBarIndex() > 0 ? bars.get(gap.startBarIndex() - 1).close() : bars.get(0).close();
                for (int i = gap.startBarIndex(); i <= Math.min(gap.endBarIndex(), result.size() - 1); i++) {
                    Bar b = bars.get(i);
                    result.set(i, new Bar(b.timestamp(), prevClose, prevClose, prevClose, prevClose, 0));
                }
            } else if (handling == GapHandling.INTERPOLATE && gap.startBarIndex() > 0 && gap.endBarIndex() + 1 < bars.size()) {
                double p0 = bars.get(gap.startBarIndex() - 1).close();
                double p1 = bars.get(gap.endBarIndex() + 1).close();
                int n = gap.endBarIndex() - gap.startBarIndex() + 1;
                for (int j = 0; j <= n && gap.startBarIndex() + j < result.size(); j++) {
                    double frac = (double) (j + 1) / (n + 2);
                    double c = p0 + (p1 - p0) * frac;
                    Bar b = bars.get(gap.startBarIndex() + j);
                    result.set(gap.startBarIndex() + j, new Bar(b.timestamp(), c, c, c, c, 0));
                }
            }
        }
        return result;
    }

    public static class Builder {
        private List<Bar> bars = List.of();
        private String symbol = "";
        private List<CorporateAction> corporateActions = List.of();
        private List<MarketEvent> marketEvents = List.of();
        private List<MissingDataGap> gaps = List.of();

        public Builder bars(List<Bar> bars) {
            this.bars = bars;
            return this;
        }

        public Builder symbol(String symbol) {
            this.symbol = symbol;
            return this;
        }

        public Builder corporateActions(List<CorporateAction> actions) {
            this.corporateActions = actions;
            return this;
        }

        public Builder marketEvents(List<MarketEvent> events) {
            this.marketEvents = events;
            return this;
        }

        public Builder gaps(List<MissingDataGap> gaps) {
            this.gaps = gaps;
            return this;
        }

        public MarketDataContext build() {
            return new MarketDataContext(bars, symbol, corporateActions, marketEvents, gaps);
        }
    }
}
