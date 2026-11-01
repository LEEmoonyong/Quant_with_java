package backtest.api.dto;

import java.util.List;

/**
 * 백테스트용 Virtual ETF 정의 (resolver/engine 전달).
 */
public record VirtualEtfDefinitionDto(
        boolean enabled,
        String displayName,
        double basePrice,
        String weighting,
        List<String> constituents,
        /**
         * 구성 종목을 결정한 기준일(as-of date).
         * - 수정 전: Virtual ETF 구성은 "현재 시점" 기준으로 사실상 고정되어 survivorship bias 유발 가능
         * - 수정 후: 백테스트 startDate를 asOfDate로 전달하여, 가능한 범위 내에서 해당 날짜 기준으로 구성 종목을 결정한다.
         *
         * 주의: 실제 historical index constituent 데이터 연동이 없으면 완전한 과거 구성 재현은 불가능하므로,
         *       현재 구성 종목 pool에서 asOfDate 이전에 거래 가능(상장)한 종목만 필터링하는 fallback 로직을 사용한다.
         */
        String asOfDate,
        String sector,
        String industry,
        String marketCapGroup,
        String sourceType,
        int constituentCount,
        String selectionSummary,
        List<VirtualEtfPreviewDto.SelectionBreakdown> selectionBreakdown
) {
    public VirtualEtfDefinitionDto {
        constituents = constituents != null ? List.copyOf(constituents) : List.of();
        basePrice = basePrice > 0 ? basePrice : 100.0;
        weighting = weighting != null && !weighting.isBlank() ? weighting : "EQUAL";
        selectionBreakdown = selectionBreakdown != null ? List.copyOf(selectionBreakdown) : List.of();
    }
}
