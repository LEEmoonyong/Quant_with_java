package backtest.engine;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 백테스트 성과 지표.
 * 롱/숏 분리, 차입비용, CAGR, Sortino, Calmar, Expectancy 등 확장 지표 포함.
 */
public record PerformanceMetrics(
        double totalReturnPct,
        double maxDrawdownPct,
        double winRatePct,
        int totalTrades,
        int winningTrades,
        int losingTrades,
        double totalFees,
        double totalBorrowFee,
        double profitFactor,
        double sharpeRatio,
        int longTrades,
        int shortTrades,
        double longPnl,
        double shortPnl,
        double cagrPct,
        double sortinoRatio,
        double calmarRatio,
        double expectancy,
        double averageWin,
        double averageLoss,
        double averageWinPct,
        double averageLossPct,
        double payoffRatio,
        double recoveryFactor,
        double exposurePct,
        double avgHoldingPeriodDays,
        Map<String, Double> monthlyReturns,
        Map<Integer, Double> yearlyReturns
) {
    private static final int TRADING_DAYS_PER_YEAR = 252;
    private static final PerformanceMetrics EMPTY = new PerformanceMetrics(
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Map.of(), Map.of());

    public static PerformanceMetrics from(
            List<Trade> trades,
            List<Double> equityCurve,
            double initialCapital
    ) {
        return from(trades, equityCurve, initialCapital, null);
    }

    /**
     * @param bars null이면 기간 기반 지표(CAGR, Calmar, exposure 등)는 equity 길이로 추정
     */
    public static PerformanceMetrics from(
            List<Trade> trades,
            List<Double> equityCurve,
            double initialCapital,
            List<Bar> bars
    ) {
        if (equityCurve == null || equityCurve.isEmpty()) {
            throw new IllegalArgumentException("자산 곡선이 비어있습니다.");
        }

        double finalCapital = equityCurve.get(equityCurve.size() - 1);
        double totalReturnPct = initialCapital > 0
                ? ((finalCapital - initialCapital) / initialCapital) * 100.0
                : 0.0;
        double maxDrawdownPct = calculateMaxDrawdown(equityCurve);

        int totalTrades = trades != null ? trades.size() : 0;
        long winningTrades = trades != null ? trades.stream().filter(Trade::isWinner).count() : 0;
        int losingTrades = totalTrades - (int) winningTrades;
        double winRatePct = totalTrades > 0 ? ((double) winningTrades / totalTrades) * 100.0 : 0.0;

        double totalFees = trades != null
                ? trades.stream().mapToDouble(t -> t.entryOrder().fee() + t.exitOrder().fee()).sum()
                : 0;
        double totalBorrowFee = trades != null ? trades.stream().mapToDouble(Trade::borrowFee).sum() : 0;

        double grossProfit = trades != null
                ? trades.stream().filter(Trade::isWinner).mapToDouble(Trade::pnl).sum()
                : 0;
        double grossLoss = trades != null
                ? Math.abs(trades.stream().filter(t -> !t.isWinner()).mapToDouble(Trade::pnl).sum())
                : 0;
        double profitFactor = grossLoss > 0
                ? grossProfit / grossLoss
                : (grossProfit > 0 ? Double.POSITIVE_INFINITY : 0);

        double sharpeRatio = calculateSharpeRatio(equityCurve);

        int longTrades = trades != null ? (int) trades.stream().filter(Trade::isLong).count() : 0;
        int shortTrades = totalTrades - longTrades;
        double longPnl = trades != null ? trades.stream().filter(Trade::isLong).mapToDouble(Trade::pnl).sum() : 0;
        double shortPnl = trades != null ? trades.stream().filter(Trade::isShort).mapToDouble(Trade::pnl).sum() : 0;

        double years = estimateYears(equityCurve, bars);
        double cagrPct = safeCagr(initialCapital, finalCapital, years);

        double sortinoRatio = calculateSortinoRatio(equityCurve);

        double calmarRatio = maxDrawdownPct > 0 && Double.isFinite(cagrPct)
                ? cagrPct / maxDrawdownPct
                : 0;

        double[] winLoss = averageWinLoss(trades);
        double avgWin = winLoss[0];
        double avgLoss = winLoss[1];
        double[] winLossPct = averageWinLossPct(trades);
        double avgWinPct = winLossPct[0];
        double avgLossPct = winLossPct[1];
        double expectancy = (winRatePct / 100.0) * avgWin - (1 - winRatePct / 100.0) * avgLoss;

        double payoffRatio = avgLoss > 0
                ? avgWin / avgLoss
                : (avgWin > 0 ? Double.POSITIVE_INFINITY : 0);

        double netProfit = finalCapital - initialCapital;
        double mddAmount = initialCapital > 0 ? initialCapital * (maxDrawdownPct / 100.0) : 0;
        double recoveryFactor = mddAmount > 0
                ? netProfit / mddAmount
                : (netProfit > 0 ? Double.POSITIVE_INFINITY : 0);

        double totalPeriodDays = totalPeriodDays(equityCurve, bars);
        double holdingDaysTotal = holdingDaysTotal(trades);
        double exposurePct = totalPeriodDays > 0 ? (holdingDaysTotal / totalPeriodDays) * 100.0 : 0;
        double avgHoldingDays = totalTrades > 0 ? holdingDaysTotal / totalTrades : 0;

        Map<String, Double> monthlyReturns = bars != null && !bars.isEmpty()
                ? computeMonthlyReturns(equityCurve, bars)
                : Map.of();
        Map<Integer, Double> yearlyReturns = bars != null && !bars.isEmpty()
                ? computeYearlyReturns(equityCurve, bars)
                : Map.of();

        return new PerformanceMetrics(
                totalReturnPct, maxDrawdownPct, winRatePct,
                totalTrades, (int) winningTrades, losingTrades,
                totalFees, totalBorrowFee, profitFactor, sharpeRatio,
                longTrades, shortTrades, longPnl, shortPnl,
                cagrPct, sortinoRatio, calmarRatio, expectancy,
                avgWin, avgLoss, avgWinPct, avgLossPct, payoffRatio, recoveryFactor,
                exposurePct, avgHoldingDays,
                Collections.unmodifiableMap(monthlyReturns),
                Collections.unmodifiableMap(yearlyReturns)
        );
    }

    private static double safeCagr(double initial, double finalCap, double years) {
        if (initial <= 0 || years <= 0 || finalCap <= 0) return 0;
        double r = Math.pow(finalCap / initial, 1.0 / years) - 1;
        return Double.isFinite(r) ? r * 100 : 0;
    }

    private static double estimateYears(List<Double> equityCurve, List<Bar> bars) {
        if (bars != null && bars.size() >= 2) {
            long days = ChronoUnit.DAYS.between(bars.get(0).timestamp(), bars.get(bars.size() - 1).timestamp());
            return Math.max(0.0001, days / 365.25);
        }
        int tradingDays = Math.max(1, equityCurve.size() - 1);
        return Math.max(0.0001, (double) tradingDays / TRADING_DAYS_PER_YEAR);
    }

    private static double totalPeriodDays(List<Double> equityCurve, List<Bar> bars) {
        if (bars != null && bars.size() >= 2) {
            return ChronoUnit.DAYS.between(bars.get(0).timestamp(), bars.get(bars.size() - 1).timestamp()) + 1;
        }
        return Math.max(1, equityCurve.size() - 1);
    }

    private static double holdingDaysTotal(List<Trade> trades) {
        if (trades == null || trades.isEmpty()) return 0;
        return trades.stream()
                .mapToDouble(t -> ChronoUnit.DAYS.between(t.entryTime(), t.exitTime()) + 1)
                .sum();
    }

    /** [0]=avgWin, [1]=avgLoss(양수) */
    private static double[] averageWinLoss(List<Trade> trades) {
        if (trades == null || trades.isEmpty()) return new double[]{0, 0};
        double winSum = trades.stream().filter(Trade::isWinner).mapToDouble(Trade::pnl).sum();
        double lossSum = Math.abs(trades.stream().filter(t -> !t.isWinner()).mapToDouble(Trade::pnl).sum());
        long wins = trades.stream().filter(Trade::isWinner).count();
        long losses = trades.size() - wins;
        double avgWin = wins > 0 ? winSum / wins : 0;
        double avgLoss = losses > 0 ? lossSum / losses : 0;
        return new double[]{avgWin, avgLoss};
    }

    /** [0]=avgWinPct, [1]=avgLossPct(양수) - 거래당 수익률 % */
    private static double[] averageWinLossPct(List<Trade> trades) {
        if (trades == null || trades.isEmpty()) return new double[]{0, 0};
        var winners = trades.stream().filter(Trade::isWinner).mapToDouble(Trade::returnPct).toArray();
        var losers = trades.stream().filter(t -> !t.isWinner()).mapToDouble(t -> Math.abs(t.returnPct())).toArray();
        double avgWinPct = winners.length > 0 ? java.util.Arrays.stream(winners).average().orElse(0) : 0;
        double avgLossPct = losers.length > 0 ? java.util.Arrays.stream(losers).average().orElse(0) : 0;
        return new double[]{avgWinPct, avgLossPct};
    }

    /**
     * 월별 수익률: bar별 수익률을 월 단위로 compound.
     * equity 기반: ret = (equity[i+1] - equity[i]) / equity[i]
     * prev <= 0이면 해당 bar 스킵 (수익률 계산 불가)
     */
    private static Map<String, Double> computeMonthlyReturns(List<Double> equityCurve, List<Bar> bars) {
        var monthlyR = new java.util.LinkedHashMap<java.time.YearMonth, java.util.List<Double>>();
        for (int i = 0; i < bars.size() && i + 1 < equityCurve.size(); i++) {
            double prev = equityCurve.get(i);
            if (prev <= 1e-9) continue; // 분모가 0에 가까우면 스킵 (과도한 수익률 방지)
            double next = equityCurve.get(i + 1);
            double ret = (next - prev) / prev;
            var ym = java.time.YearMonth.from(bars.get(i).timestamp());
            monthlyR.computeIfAbsent(ym, k -> new java.util.ArrayList<>()).add(ret);
        }
        var out = new java.util.LinkedHashMap<String, Double>();
        for (var e : monthlyR.entrySet()) {
            double compound = 1.0;
            for (double r : e.getValue()) compound *= (1 + r);
            out.put(e.getKey().toString(), (compound - 1) * 100);
        }
        return out;
    }

    private static Map<Integer, Double> computeYearlyReturns(List<Double> equityCurve, List<Bar> bars) {
        var yearlyR = new java.util.LinkedHashMap<Integer, java.util.List<Double>>();
        for (int i = 0; i < bars.size() && i + 1 < equityCurve.size(); i++) {
            double prev = equityCurve.get(i);
            if (prev <= 1e-9) continue;
            double ret = (equityCurve.get(i + 1) - prev) / prev;
            int y = bars.get(i).timestamp().getYear();
            yearlyR.computeIfAbsent(y, k -> new java.util.ArrayList<>()).add(ret);
        }
        var out = new java.util.LinkedHashMap<Integer, Double>();
        for (var e : yearlyR.entrySet()) {
            double compound = 1.0;
            for (double r : e.getValue()) compound *= (1 + r);
            out.put(e.getKey(), (compound - 1) * 100);
        }
        return out;
    }

    /**
     * 특정 구간의 거래·자산곡선으로 성과 계산. Train/Test 분할용.
     */
    public static PerformanceMetrics fromSubset(
            List<Trade> trades,
            List<Double> equityCurve,
            double initialCapital
    ) {
        if (equityCurve == null || equityCurve.isEmpty()) {
            return empty();
        }
        return from(trades, equityCurve, initialCapital);
    }

    /**
     * Train/Test 분할용: 거래와 자산곡선을 타임스탬프 기준으로 분리.
     */
    public static PerformanceMetrics fromFilteredByExitTime(
            List<Trade> trades,
            List<Double> equityCurve,
            double initialCapital,
            Predicate<LocalDateTime> exitTimeInRange
    ) {
        List<Trade> filtered = trades != null
                ? trades.stream().filter(t -> exitTimeInRange.test(t.exitTime())).toList()
                : List.of();
        return from(filtered, equityCurve, initialCapital);
    }

    public static PerformanceMetrics empty() {
        return EMPTY;
    }

    private static double calculateSharpeRatio(List<Double> equityCurve) {
        if (equityCurve == null || equityCurve.size() < 2) return 0;
        List<Double> returns = periodReturns(equityCurve);
        if (returns.isEmpty()) return 0;
        double mean = returns.stream().mapToDouble(d -> d).average().orElse(0);
        double variance = returns.stream().mapToDouble(r -> (r - mean) * (r - mean)).sum() / returns.size();
        double std = variance > 0 ? Math.sqrt(variance) : 0;
        return std > 0 ? (mean / std) * Math.sqrt(TRADING_DAYS_PER_YEAR) : 0;
    }

    private static double calculateSortinoRatio(List<Double> equityCurve) {
        List<Double> returns = periodReturns(equityCurve);
        if (returns.size() < 2) return 0;
        double mean = returns.stream().mapToDouble(d -> d).average().orElse(0);
        double downsideVariance = returns.stream()
                .filter(r -> r < 0)
                .mapToDouble(r -> r * r)
                .sum();
        int n = returns.size();
        double downsideStd = n > 0 && downsideVariance > 0 ? Math.sqrt(downsideVariance / n) : 0;
        return downsideStd > 0 ? (mean / downsideStd) * Math.sqrt(TRADING_DAYS_PER_YEAR) : 0;
    }

    private static List<Double> periodReturns(List<Double> equityCurve) {
        var ret = new java.util.ArrayList<Double>();
        for (int i = 1; i < equityCurve.size(); i++) {
            double prev = equityCurve.get(i - 1);
            if (prev > 1e-9 && Double.isFinite(prev)) {
                double r = (equityCurve.get(i) - prev) / prev;
                if (Double.isFinite(r)) ret.add(r);
            }
        }
        return ret;
    }

    /**
     * MDD: running peak 대비 하락률.
     * drawdown = (peak - equity) / peak * 100
     * peak가 0이거나 비정상 값이면 방어.
     */
    private static double calculateMaxDrawdown(List<Double> equityCurve) {
        if (equityCurve == null || equityCurve.isEmpty()) return 0;
        double peak = Math.max(1e-9, equityCurve.get(0));
        double maxDrawdown = 0.0;
        for (double equity : equityCurve) {
            if (equity > peak && Double.isFinite(equity)) peak = equity;
            if (peak <= 1e-9) continue;
            double dd = ((peak - equity) / peak) * 100.0;
            if (Double.isFinite(dd) && dd > maxDrawdown) maxDrawdown = Math.min(100.0, dd);
        }
        return maxDrawdown;
    }
}
