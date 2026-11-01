package backtest.api.dto;

import java.util.List;

/**
 * 시그널 스캔 요청.
 * - signalId: 사용할 시그널
 * - exchanges: ["NASDAQ"], ["NYSE"], 또는 비어있음/["ALL"] = 모든 증시
 * - sectors: 선택 섹터들. 비어있음/["ALL"] = 모든 섹터
 * - maxCandidates: 평가 대상 상위 시가총액 종목 수 제한 (성능)
 */
public record SignalScanRequestDto(
        String signalId,
        List<String> exchanges,
        List<String> sectors,
        Integer maxCandidates
) {
    public SignalScanRequestDto {
        exchanges = exchanges != null ? List.copyOf(exchanges) : List.of();
        sectors = sectors != null ? List.copyOf(sectors) : List.of();
    }
}
