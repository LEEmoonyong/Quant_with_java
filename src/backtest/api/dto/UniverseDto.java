package backtest.api.dto;

import java.util.List;

/**
 * 유니버스 설정: ALL | SYMBOLS | SECTORS | INDUSTRIES.
 * INDUSTRIES 시 selectedSector/selectedIndustry/marketCapGroup/virtualEtf 사용.
 */
public record UniverseDto(
        String mode,
        List<String> symbols,
        List<String> sectors,
        List<String> industries,
        String selectedSector,
        String selectedIndustry,
        String marketCapGroup,
        Boolean useVirtualEtf,
        VirtualEtfDto virtualEtf,
        List<SectorIndustrySelectionDto> sectorIndustrySelections
) {
    public UniverseDto {
        mode = mode != null ? mode.toUpperCase() : "ALL";
        symbols = symbols != null ? List.copyOf(symbols) : List.of();
        sectors = sectors != null ? List.copyOf(sectors) : List.of();
        industries = industries != null ? List.copyOf(industries) : List.of();
        sectorIndustrySelections = sectorIndustrySelections != null ? List.copyOf(sectorIndustrySelections) : List.of();
    }

    public UniverseDto(String mode, List<String> symbols, List<String> sectors) {
        this(mode, symbols, sectors, null, null, null, null, null, null, null);
    }

    public static UniverseDto all() {
        return new UniverseDto("ALL", List.of(), List.of());
    }

    public record VirtualEtfDto(
            boolean enabled,
            double basePrice,
            String weighting,
            int constituentCount,
            List<String> constituents,
            String displayName,
            String sourceType
    ) {
        public VirtualEtfDto {
            constituents = constituents != null ? List.copyOf(constituents) : List.of();
        }
    }

    /**
     * 섹터/산업 selection 블록 DTO. Phase1에서는 구조만 추가하고 이후 phase에서 사용.
     */
    public record SectorIndustrySelectionDto(
            String sector,
            List<String> industries,
            String capGroup
    ) {
        public SectorIndustrySelectionDto {
            industries = industries != null ? List.copyOf(industries) : List.of();
        }
    }
}
