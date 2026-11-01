package backtest.engine.report;

import backtest.engine.BacktestResult;

import java.util.List;
import java.util.Map;

/**
 * 기관형 성과 리포트 포맷터.
 * PerformanceReport를 텍스트/마크다운으로 출력.
 */
public final class ReportGenerator {

    private final String lineSeparator;
    private final String numFormat;
    private final String pctFormat;

    public ReportGenerator() {
        this(System.lineSeparator(), "%.2f", "%.2f%%");
    }

    public ReportGenerator(String lineSeparator, String numFormat, String pctFormat) {
        this.lineSeparator = lineSeparator;
        this.numFormat = numFormat;
        this.pctFormat = pctFormat;
    }

    /**
     * BacktestResult로 전체 리포트 생성. result에 bars가 포함되어 있으면 사용.
     */
    public String generate(BacktestResult result) {
        return generate(result, null, null);
    }

    public String generate(BacktestResult result, List<Double> benchmarkReturns) {
        return generate(result, null, benchmarkReturns);
    }

    public String generateWithBars(BacktestResult result, List<backtest.engine.Bar> bars) {
        return generate(result, bars, null);
    }

    public String generate(BacktestResult result, List<backtest.engine.Bar> bars,
                           List<Double> benchmarkReturns) {
        PerformanceReport report = MetricsCalculator.fromResult(result, bars, benchmarkReturns);
        return generate(report);
    }

    public String generate(PerformanceReport report) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== 성과 리포트 ===\n");

        InstitutionalMetrics m = report.metrics();
        sb.append(lineSeparator).append("--- 핵심 지표 ---\n");
        sb.append("Total Return: ").append(formatPct(m.totalReturnPct())).append(lineSeparator);
        sb.append("CAGR: ").append(formatPct(m.cagrPct())).append(lineSeparator);
        sb.append("Max Drawdown: ").append(formatPct(m.maxDrawdownPct())).append(lineSeparator);
        sb.append("Sharpe Ratio: ").append(formatNum(m.sharpeRatio())).append(lineSeparator);
        sb.append("Sortino Ratio: ").append(formatNum(m.sortinoRatio())).append(lineSeparator);
        sb.append("Calmar Ratio: ").append(formatNum(m.calmarRatio())).append(lineSeparator);
        sb.append("Profit Factor: ").append(formatNum(m.profitFactor())).append(lineSeparator);

        sb.append(lineSeparator).append("--- 거래 지표 ---\n");
        sb.append("Total Trades: ").append(m.totalTrades()).append(lineSeparator);
        sb.append("Win Rate: ").append(formatPct(m.winRatePct())).append(lineSeparator);
        sb.append("Expectancy: ").append(formatNum(m.expectancy())).append(lineSeparator);
        sb.append("Average Win: ").append(formatNum(m.averageWin())).append(lineSeparator);
        sb.append("Average Loss: ").append(formatNum(m.averageLoss())).append(lineSeparator);
        sb.append("Payoff Ratio: ").append(formatNum(m.payoffRatio())).append(lineSeparator);

        sb.append(lineSeparator).append("--- 포트폴리오 ---\n");
        sb.append("Recovery Factor: ").append(formatNum(m.recoveryFactor())).append(lineSeparator);
        sb.append("Exposure: ").append(formatPct(m.exposurePct())).append(lineSeparator);
        sb.append("Avg Holding Period: ").append(formatNum(m.avgHoldingPeriodDays())).append(" days\n");
        sb.append("Turnover: ").append(formatNum(m.turnover())).append(lineSeparator);

        ReturnBreakdown rb = report.returnBreakdown();
        if (!rb.monthlyReturns().isEmpty()) {
            sb.append(lineSeparator).append("--- 월별 수익률 ---\n");
            rb.monthlyReturns().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(e -> sb.append("  ").append(e.getKey()).append(": ")
                            .append(formatPct(e.getValue())).append(lineSeparator));
        }
        if (!rb.yearlyReturns().isEmpty()) {
            sb.append(lineSeparator).append("--- 연도별 수익률 ---\n");
            rb.yearlyReturns().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(e -> sb.append("  ").append(e.getKey()).append(": ")
                            .append(formatPct(e.getValue())).append(lineSeparator));
        }

        report.benchmark().ifPresent(bench -> {
            sb.append(lineSeparator).append("--- 벤치마크 대비 ---\n");
            sb.append("Alpha: ").append(formatPct(bench.alpha())).append(lineSeparator);
            sb.append("Beta: ").append(formatNum(bench.beta())).append(lineSeparator);
            sb.append("Information Ratio: ").append(formatNum(bench.informationRatio())).append(lineSeparator);
        });

        return sb.toString();
    }

    public String generateMarkdown(PerformanceReport report) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 성과 리포트\n\n");

        InstitutionalMetrics m = report.metrics();
        sb.append("## 핵심 지표\n| 지표 | 값 |\n|------|-----|\n");
        sb.append("| Total Return | ").append(formatPct(m.totalReturnPct())).append(" |\n");
        sb.append("| CAGR | ").append(formatPct(m.cagrPct())).append(" |\n");
        sb.append("| Max Drawdown | ").append(formatPct(m.maxDrawdownPct())).append(" |\n");
        sb.append("| Sharpe Ratio | ").append(formatNum(m.sharpeRatio())).append(" |\n");
        sb.append("| Sortino Ratio | ").append(formatNum(m.sortinoRatio())).append(" |\n");
        sb.append("| Calmar Ratio | ").append(formatNum(m.calmarRatio())).append(" |\n");
        sb.append("| Profit Factor | ").append(formatNum(m.profitFactor())).append(" |\n");

        sb.append("\n## 거래 지표\n| 지표 | 값 |\n|------|-----|\n");
        sb.append("| Total Trades | ").append(m.totalTrades()).append(" |\n");
        sb.append("| Win Rate | ").append(formatPct(m.winRatePct())).append(" |\n");
        sb.append("| Expectancy | ").append(formatNum(m.expectancy())).append(" |\n");
        sb.append("| Average Win | ").append(formatNum(m.averageWin())).append(" |\n");
        sb.append("| Average Loss | ").append(formatNum(m.averageLoss())).append(" |\n");
        sb.append("| Payoff Ratio | ").append(formatNum(m.payoffRatio())).append(" |\n");

        sb.append("\n## 포트폴리오\n| 지표 | 값 |\n|------|-----|\n");
        sb.append("| Recovery Factor | ").append(formatNum(m.recoveryFactor())).append(" |\n");
        sb.append("| Exposure | ").append(formatPct(m.exposurePct())).append(" |\n");
        sb.append("| Avg Holding Period | ").append(formatNum(m.avgHoldingPeriodDays())).append(" days |\n");
        sb.append("| Turnover | ").append(formatNum(m.turnover())).append(" |\n");

        ReturnBreakdown rb = report.returnBreakdown();
        if (!rb.monthlyReturns().isEmpty()) {
            sb.append("\n## 월별 수익률\n| 월 | 수익률 |\n|------|------|\n");
            rb.monthlyReturns().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(e -> sb.append("| ").append(e.getKey()).append(" | ")
                            .append(formatPct(e.getValue())).append(" |\n"));
        }
        if (!rb.yearlyReturns().isEmpty()) {
            sb.append("\n## 연도별 수익률\n| 연도 | 수익률 |\n|------|------|\n");
            rb.yearlyReturns().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(e -> sb.append("| ").append(e.getKey()).append(" | ")
                            .append(formatPct(e.getValue())).append(" |\n"));
        }

        report.benchmark().ifPresent(bench -> {
            sb.append("\n## 벤치마크 대비\n| 지표 | 값 |\n|------|-----|\n");
            sb.append("| Alpha | ").append(formatPct(bench.alpha())).append(" |\n");
            sb.append("| Beta | ").append(formatNum(bench.beta())).append(" |\n");
            sb.append("| Information Ratio | ").append(formatNum(bench.informationRatio())).append(" |\n");
        });

        return sb.toString();
    }

    /**
     * 전략 vs 벤치마크 비교 리포트 출력.
     */
    public String generateComparative(ComparativePerformanceReport report) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== 전략 vs 벤치마크 비교 리포트 ===\n");
        sb.append(lineSeparator);

        sb.append("--- 수익률 ---\n");
        sb.append("전략 총수익률: ").append(formatPct(report.strategyTotalReturnPct())).append(lineSeparator);
        sb.append("벤치마크 총수익률: ").append(formatPct(report.benchmarkTotalReturnPct())).append(lineSeparator);
        sb.append("초과수익률(Excess Return): ").append(formatPct(report.metrics().excessReturnPct())).append(lineSeparator);

        sb.append(lineSeparator).append("--- 벤치마크 대비 지표 ---\n");
        sb.append("Alpha: ").append(formatPct(report.metrics().alphaPct())).append(lineSeparator);
        sb.append("Beta: ").append(formatNum(report.metrics().beta())).append(lineSeparator);
        sb.append("Tracking Error: ").append(formatPct(report.metrics().trackingErrorPct())).append(lineSeparator);
        sb.append("Information Ratio: ").append(formatNum(report.metrics().informationRatio())).append(lineSeparator);

        sb.append(lineSeparator).append("--- MDD 비교 ---\n");
        sb.append("전략 Max Drawdown: ").append(formatPct(report.metrics().strategyMaxDrawdownPct())).append(lineSeparator);
        sb.append("벤치마크 Max Drawdown: ").append(formatPct(report.metrics().benchmarkMaxDrawdownPct())).append(lineSeparator);

        sb.append(lineSeparator).append("--- 차트 데이터 (상위 5포인트) ---\n");
        List<ChartDataPoint> chart = report.chartData();
        int show = Math.min(5, chart.size());
        for (int i = 0; i < show; i++) {
            ChartDataPoint p = chart.get(i);
            sb.append("  ").append(p.timestamp()).append(" | 전략: ").append(formatPct(p.strategyCumulativeReturnPct()))
                    .append(" | 벤치: ").append(formatPct(p.benchmarkCumulativeReturnPct()))
                    .append(" | 전략DD: ").append(formatPct(p.strategyDrawdownPct()))
                    .append(" | 벤치DD: ").append(formatPct(p.benchmarkDrawdownPct())).append(lineSeparator);
        }
        if (chart.size() > 5) {
            sb.append("  ... (총 ").append(chart.size()).append(" 포인트)\n");
        }

        return sb.toString();
    }

    private String formatNum(double v) {
        return String.format(numFormat, v);
    }

    private String formatPct(double v) {
        return String.format(pctFormat, v);
    }
}
