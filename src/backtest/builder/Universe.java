package backtest.builder;

import java.util.List;

/**
 * 유니버스 설정: ALL | SYMBOLS | SECTORS | INDUSTRIES.
 * INDUSTRIES 시 selectedSector/selectedIndustry/marketCapGroup으로 virtual ETF 구성.
 */
public record Universe(
        String mode,
        List<String> symbols,
        List<String> sectors,
        List<String> industries,
        String selectedSector,
        String selectedIndustry,
        String marketCapGroup,
        Boolean useVirtualEtf,
        VirtualEtfSpec virtualEtf,
        List<SectorIndustrySelection> sectorIndustrySelections
) {
    public Universe {
        mode = mode != null ? mode.toUpperCase() : "ALL";
        symbols = symbols != null ? List.copyOf(symbols) : List.of();
        sectors = sectors != null ? List.copyOf(sectors) : List.of();
        industries = industries != null ? List.copyOf(industries) : List.of();
        sectorIndustrySelections = sectorIndustrySelections != null ? List.copyOf(sectorIndustrySelections) : List.of();
    }

    public Universe(String mode, List<String> symbols, List<String> sectors) {
        this(mode, symbols, sectors, null, null, null, null, null, null, null);
    }

    public static Universe all() {
        return new Universe("ALL", List.of(), List.of());
    }

    /** Virtual ETF 사용 여부: useVirtualEtf=true 이고 virtualEtf 스펙이 있으면 true */
    public boolean isVirtualEtfEnabled() {
        return Boolean.TRUE.equals(useVirtualEtf) && virtualEtf != null && virtualEtf.enabled();
    }

    /** Virtual ETF 상세 (basePrice, weighting, constituents 등). */
    public record VirtualEtfSpec(
            boolean enabled,
            double basePrice,
            String weighting,
            int constituentCount,
            List<String> constituents,
            String displayName
    ) {
        public VirtualEtfSpec {
            constituents = constituents != null ? List.copyOf(constituents) : List.of();
        }
    }

    /**
     * 섹터/산업 선택 블록. sector별로 industries(ANY 포함)와 capGroup을 가질 수 있다.
     * Phase1에서는 구조만 추가하고, 이후 phase에서 실제 로직에 사용한다.
     */
    public record SectorIndustrySelection(
            String sector,
            List<String> industries,
            String capGroup
    ) {
        public SectorIndustrySelection {
            industries = industries != null ? List.copyOf(industries) : List.of();
        }
    }
}
