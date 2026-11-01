package backtest.portfolio;

import backtest.engine.Bar;

import java.time.LocalDate;
import java.util.*;

/**
 * 멀티 종목 시계열. 날짜별로 병합.
 */
public class MultiAssetTimeSeries {

    private final Map<String, List<Bar>> barsBySymbol;
    private final List<LocalDate> tradingDates;
    private final Map<String, String> symbolToSector;

    public MultiAssetTimeSeries(Map<String, List<Bar>> barsBySymbol) {
        this(barsBySymbol, Map.of());
    }

    public MultiAssetTimeSeries(Map<String, List<Bar>> barsBySymbol, Map<String, String> symbolToSector) {
        this.barsBySymbol = barsBySymbol != null ? barsBySymbol : Map.of();
        this.symbolToSector = symbolToSector != null ? symbolToSector : Map.of();
        this.tradingDates = buildTradingDates();
    }

    private List<LocalDate> buildTradingDates() {
        Set<LocalDate> dates = new TreeSet<>();
        for (List<Bar> bars : barsBySymbol.values()) {
            for (Bar b : bars) {
                dates.add(b.timestamp().toLocalDate());
            }
        }
        return new ArrayList<>(dates);
    }

    public List<LocalDate> getTradingDates() {
        return Collections.unmodifiableList(tradingDates);
    }

    public Map<String, Double> getPricesAt(LocalDate date) {
        Map<String, Double> prices = new HashMap<>();
        for (Map.Entry<String, List<Bar>> e : barsBySymbol.entrySet()) {
            Bar bar = findBarAt(e.getValue(), date);
            if (bar != null) {
                prices.put(e.getKey(), bar.close());
            }
        }
        return prices;
    }

    public Bar getBar(String symbol, LocalDate date) {
        List<Bar> bars = barsBySymbol.get(symbol);
        return bars != null ? findBarAt(bars, date) : null;
    }

    private static Bar findBarAt(List<Bar> bars, LocalDate date) {
        for (Bar b : bars) {
            if (b.timestamp().toLocalDate().equals(date)) return b;
        }
        return null;
    }

    public Set<String> getSymbols() {
        return new HashSet<>(barsBySymbol.keySet());
    }

    public String getSector(String symbol) {
        return symbolToSector.getOrDefault(symbol, "");
    }
}
