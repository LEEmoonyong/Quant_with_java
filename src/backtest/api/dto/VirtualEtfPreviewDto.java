package backtest.api.dto;

import java.util.List;

/**
 * Virtual ETF 미리보기/정의.
 * sector + (industry 또는 ANY) + marketCapGroup 기준 구성 종목, basePrice 100, 동일가중.
 */
public record VirtualEtfPreviewDto(
        String sector,
        String industry,
        String marketCapGroup,
        String sourceType,
        int constituentCount,
        List<String> constituents,
        String displayName,
        double basePrice,
        String weighting,
        String selectionSummary,
        List<SelectionBreakdown> selectionBreakdown
) {
    public VirtualEtfPreviewDto {
        constituents = constituents != null ? List.copyOf(constituents) : List.of();
        basePrice = basePrice > 0 ? basePrice : 100.0;
        weighting = weighting != null && !weighting.isBlank() ? weighting : "EQUAL";
        selectionBreakdown = selectionBreakdown != null ? List.copyOf(selectionBreakdown) : List.of();
    }

    public record SelectionBreakdown(
            String sector,
            List<String> industries,
            String capGroup,
            int matchedSymbolCount,
            String sourceType,
            List<String> warnings
    ) {
        public SelectionBreakdown {
            industries = industries != null ? List.copyOf(industries) : List.of();
            warnings = warnings != null ? List.copyOf(warnings) : List.of();
        }
    }
}
