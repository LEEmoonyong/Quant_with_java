package backtest.api.service;

import backtest.api.dto.*;
import backtest.engine.*;
import backtest.engine.report.ReportGenerator;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 리포트 생성 API 서비스.
 */
@Service
public class ReportApiService {

    public String generateReport(BacktestResponseDto result, List<BarDto> bars) {
        if (result == null) return "";
        List<Bar> barList = bars != null && !bars.isEmpty()
                ? bars.stream().map(b -> new Bar(b.timestamp(), b.open(), b.high(), b.low(), b.close(), b.volume())).toList()
                : null;
        BacktestResult br = toBacktestResult(result, barList);
        ReportGenerator gen = new ReportGenerator();
        return gen.generate(br, barList, null);
    }

    private BacktestResult toBacktestResult(BacktestResponseDto r, List<Bar> bars) {
        int winning = r.tradeCount() > 0 ? (int) (r.tradeCount() * r.winRate() / 100) : 0;
        PerformanceMetrics m = new PerformanceMetrics(
                r.totalReturn(), r.maxDrawdown(), r.winRate(), r.tradeCount(),
                winning, r.tradeCount() - winning,
                0, 0, 0, r.sharpeRatio(), r.tradeCount(), 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, java.util.Map.of(), java.util.Map.of());
        return new BacktestResult(List.of(), List.of(), r.equityCurve(), m, BacktestConfig.defaults(), null, bars);
    }
}
