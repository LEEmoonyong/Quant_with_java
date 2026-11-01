package backtest.api.service;

import backtest.api.dto.IndustryDto;

import java.util.*;

/**
 * sector/industry의 기준 truth source (정렬/라벨 포함).
 * <p>
 * - UI/API/preview/resolver/backtest가 동일한 목록을 사용하도록 한다.
 * - value는 안정적인 ASCII slug, label은 UI 표시용 원문(En dash 포함).
 */
public final class FallbackSectorIndustryCatalog {

    private FallbackSectorIndustryCatalog() {}

    public static final List<String> SECTORS = List.of(
            "Technology",
            "Communication Services",
            "Consumer Cyclical",
            "Consumer Defensive",
            "Financial Services",
            "Healthcare",
            "Industrials",
            "Energy",
            "Basic Materials",
            "Real Estate",
            "Utilities"
    );

    private record IndustryDef(String value, String label) {}

    private static final Map<String, List<IndustryDef>> BY_SECTOR = Map.ofEntries(
            Map.entry("Technology", List.of(
                    def("semiconductors", "Semiconductors"),
                    def("semiconductor-equipment", "Semiconductor Equipment"),
                    def("software-infrastructure", "Software – Infrastructure"),
                    def("software-application", "Software – Application"),
                    def("information-technology-services", "Information Technology Services"),
                    def("electronic-components", "Electronic Components"),
                    def("computer-hardware", "Computer Hardware"),
                    def("consumer-electronics", "Consumer Electronics"),
                    def("communication-equipment", "Communication Equipment")
            )),
            Map.entry("Healthcare", List.of(
                    def("biotechnology", "Biotechnology"),
                    def("drug-manufacturers-general", "Drug Manufacturers – General"),
                    def("drug-manufacturers-specialty", "Drug Manufacturers – Specialty"),
                    def("medical-devices", "Medical Devices"),
                    def("diagnostics-research", "Diagnostics & Research"),
                    def("healthcare-plans", "Healthcare Plans"),
                    def("healthcare-providers", "Healthcare Providers"),
                    def("medical-distribution", "Medical Distribution")
            )),
            Map.entry("Financial Services", List.of(
                    def("banks-diversified", "Banks – Diversified"),
                    def("banks-regional", "Banks – Regional"),
                    def("asset-management", "Asset Management"),
                    def("capital-markets", "Capital Markets"),
                    def("financial-data-exchanges", "Financial Data & Exchanges"),
                    def("insurance-life", "Insurance – Life"),
                    def("insurance-property-casualty", "Insurance – Property & Casualty"),
                    def("credit-services", "Credit Services")
            )),
            Map.entry("Consumer Cyclical", List.of(
                    def("auto-manufacturers", "Auto Manufacturers"),
                    def("auto-parts", "Auto Parts"),
                    def("homebuilding", "Homebuilding"),
                    def("residential-construction", "Residential Construction"),
                    def("travel-services", "Travel Services"),
                    def("lodging-hotels", "Lodging (Hotels)"),
                    def("restaurants", "Restaurants"),
                    def("specialty-retail", "Specialty Retail")
            )),
            Map.entry("Consumer Defensive", List.of(
                    def("discount-stores", "Discount Stores"),
                    def("grocery-stores", "Grocery Stores"),
                    def("packaged-foods", "Packaged Foods"),
                    def("beverages-non-alcoholic", "Beverages – Non-Alcoholic"),
                    def("beverages-brewers", "Beverages – Brewers"),
                    def("household-personal-products", "Household & Personal Products"),
                    def("tobacco", "Tobacco")
            )),
            Map.entry("Energy", List.of(
                    def("oil-gas-integrated", "Oil & Gas Integrated"),
                    def("oil-gas-ep", "Oil & Gas E&P"),
                    def("oil-gas-equipment-services", "Oil & Gas Equipment & Services"),
                    def("oil-gas-midstream", "Oil & Gas Midstream"),
                    def("oil-gas-refining-marketing", "Oil & Gas Refining & Marketing"),
                    def("thermal-coal", "Thermal Coal"),
                    def("uranium", "Uranium")
            )),
            Map.entry("Industrials", List.of(
                    def("aerospace-defense", "Aerospace & Defense"),
                    def("industrial-machinery", "Industrial Machinery"),
                    def("farm-heavy-equipment", "Farm & Heavy Equipment"),
                    def("electrical-equipment", "Electrical Equipment"),
                    def("engineering-construction", "Engineering & Construction"),
                    def("integrated-freight-logistics", "Integrated Freight & Logistics"),
                    def("railroads", "Railroads")
            )),
            Map.entry("Utilities", List.of(
                    def("utilities-regulated-electric", "Utilities – Regulated Electric"),
                    def("utilities-regulated-gas", "Utilities – Regulated Gas"),
                    def("utilities-regulated-water", "Utilities – Regulated Water"),
                    def("utilities-diversified", "Utilities – Diversified"),
                    def("independent-power-producers", "Independent Power Producers"),
                    def("renewable-utilities", "Renewable Utilities")
            )),
            Map.entry("Real Estate", List.of(
                    def("reit-retail", "REIT – Retail"),
                    def("reit-residential", "REIT – Residential"),
                    def("reit-industrial", "REIT – Industrial"),
                    def("reit-office", "REIT – Office"),
                    def("reit-healthcare", "REIT – Healthcare"),
                    def("reit-data-centers", "REIT – Data Centers"),
                    def("real-estate-services", "Real Estate Services")
            )),
            Map.entry("Basic Materials", List.of(
                    def("specialty-chemicals", "Specialty Chemicals"),
                    def("agricultural-inputs", "Agricultural Inputs"),
                    def("steel", "Steel"),
                    def("aluminum", "Aluminum"),
                    def("copper", "Copper"),
                    def("gold", "Gold"),
                    def("paper-paper-products", "Paper & Paper Products")
            )),
            Map.entry("Communication Services", List.of(
                    def("telecom-services", "Telecom Services"),
                    def("internet-content-information", "Internet Content & Information"),
                    def("entertainment", "Entertainment"),
                    def("broadcasting", "Broadcasting"),
                    def("advertising-agencies", "Advertising Agencies"),
                    def("electronic-gaming-multimedia", "Electronic Gaming & Multimedia")
            ))
    );

    private static IndustryDef def(String value, String label) {
        return new IndustryDef(value, label);
    }

    public static List<IndustryDto> industriesForSector(String sector) {
        if (sector == null || sector.isBlank()) return List.of();
        List<IndustryDef> defs = BY_SECTOR.get(sector);
        if (defs == null) return List.of();
        List<IndustryDto> out = new ArrayList<>(defs.size());
        for (IndustryDef d : defs) {
            out.add(new IndustryDto(sector, d.value(), d.label(), "fallback"));
        }
        return List.copyOf(out);
    }

    public static boolean isValidSector(String sector) {
        if (sector == null) return false;
        return SECTORS.stream().anyMatch(s -> s.equalsIgnoreCase(sector));
    }

    public static boolean isValidIndustryValue(String sector, String industryValue) {
        if (sector == null || industryValue == null) return false;
        List<IndustryDef> defs = BY_SECTOR.get(sector);
        if (defs == null) return false;
        return defs.stream().anyMatch(d -> d.value().equalsIgnoreCase(industryValue));
    }

    /**
     * sector 내에서 industry 입력이 value 또는 label 인 경우 value로 정규화한다.
     * 매칭 실패 시 null 반환.
     */
    public static String resolveIndustryValue(String sector, String valueOrLabel) {
        if (sector == null || sector.isBlank() || valueOrLabel == null || valueOrLabel.isBlank()) return null;
        List<IndustryDef> defs = BY_SECTOR.get(sector);
        if (defs == null) return null;
        String in = valueOrLabel.trim();
        for (IndustryDef d : defs) {
            if (d.value().equalsIgnoreCase(in)) return d.value();
            if (d.label().equalsIgnoreCase(in)) return d.value();
        }
        return null;
    }

    /**
     * industry value/label로 sector를 역추론한다.
     */
    public static String inferSectorByIndustry(String valueOrLabel) {
        if (valueOrLabel == null || valueOrLabel.isBlank()) return null;
        String in = valueOrLabel.trim();
        for (String sector : SECTORS) {
            List<IndustryDef> defs = BY_SECTOR.get(sector);
            if (defs == null) continue;
            for (IndustryDef d : defs) {
                if (d.value().equalsIgnoreCase(in) || d.label().equalsIgnoreCase(in)) {
                    return sector;
                }
            }
        }
        return null;
    }

    public static String resolveIndustryLabel(String sector, String industryValue) {
        if (sector == null || industryValue == null) return industryValue;
        List<IndustryDef> defs = BY_SECTOR.get(sector);
        if (defs == null) return industryValue;
        return defs.stream()
                .filter(d -> d.value().equalsIgnoreCase(industryValue))
                .map(IndustryDef::label)
                .findFirst()
                .orElse(industryValue);
    }
}

