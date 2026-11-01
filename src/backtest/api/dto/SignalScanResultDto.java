package backtest.api.dto;

import java.util.List;

/**
 * 시그널 스캔 결과.
 * matches: 매수 신호가 발생한 종목 (시가총액 내림차순).
 * scannedCount: 실제 평가한 종목 수, candidateCount: 후보 종목 수.
 */
public record SignalScanResultDto(
        List<Match> matches,
        int candidateCount,
        int scannedCount,
        List<String> warnings
) {
    public record Match(
            String ticker,
            String companyName,
            String exchange,
            String sector,
            double marketCap,
            double lastClose,
            double prevClose,
            double changePct,
            String lastDate
    ) {}
}
