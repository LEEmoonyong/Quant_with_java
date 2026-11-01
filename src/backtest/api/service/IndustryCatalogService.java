package backtest.api.service;

import backtest.api.dto.IndustryDto;
import backtest.engine.data.Timeframe;
import backtest.service.MarketDataService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Industry 카탈로그. sector/industry별 종목 + 시가총액.
 * 샘플 데이터 포함. 향후 외부 API로 교체 가능.
 */
@Service
public class IndustryCatalogService {

    private static final Logger log = LoggerFactory.getLogger(IndustryCatalogService.class);

    /** ticker -> (sector, industry, marketCap) */
    private static final Map<String, ConstituentMeta> CATALOG = buildCatalog();

    private final ExternalIndustryCatalogService externalIndustryCatalogService;
    /**
     * MarketDataService를 ObjectProvider로 받아 순환 의존성 회피.
     * (VirtualEtfService → IndustryCatalogService → MarketDataService 의 간접 조회)
     */
    private final ObjectProvider<MarketDataService> marketDataServiceProvider;

    public IndustryCatalogService(ExternalIndustryCatalogService externalIndustryCatalogService,
                                  ObjectProvider<MarketDataService> marketDataServiceProvider) {
        this.externalIndustryCatalogService = externalIndustryCatalogService;
        this.marketDataServiceProvider = marketDataServiceProvider;
    }

    public List<String> getSectors() {
        return CATALOG.values().stream()
                .map(ConstituentMeta::sector)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
    }

    /** 시그널 스캐너용 카탈로그 구성종목 정보 (외부 노출용). */
    public record CatalogConstituent(String ticker, String companyName, String sector, double marketCap) {}

    /**
     * 카탈로그 전체 구성종목을 시가총액 내림차순으로 반환.
     * sectorFilter가 비어있으면 모든 섹터, 아니면 해당 섹터만 필터링.
     */
    public List<CatalogConstituent> getAllConstituents(Collection<String> sectorFilter) {
        boolean noFilter = sectorFilter == null || sectorFilter.isEmpty();
        return CATALOG.values().stream()
                .filter(ConstituentMeta::tradable)
                .filter(m -> noFilter || sectorFilter.stream().anyMatch(s -> s != null && s.equalsIgnoreCase(m.sector())))
                .map(m -> new CatalogConstituent(m.ticker(), m.companyName(), m.sector(), m.marketCap()))
                .sorted(Comparator.comparingDouble(CatalogConstituent::marketCap).reversed())
                .toList();
    }

    /**
     * industry 목록. sector가 지정된 경우 해당 sector에 속한 industry만 반환.
     * sector가 null/blank이면 빈 목록을 반환해 프론트에서 섹터를 먼저 선택하도록 유도한다.
     * <p>
     * 우선 외부(Finviz 등) 카탈로그를 시도하고, 실패하거나 비어 있으면
     * 로컬 fallback 카탈로그를 사용한다.
     */
    public List<IndustryDto> getIndustries(String sector) {
        if (sector == null || sector.isBlank()) {
            return List.of();
        }
        // 기준 truth source: 고정된 fallback catalog만 반환 (정렬 포함)
        // 외부(Finviz) 결과는 무분별하게 섞지 않고, 확장 옵션으로만 별도 사용한다.
        return FallbackSectorIndustryCatalog.industriesForSector(sector);
    }

    /**
     * sector 전체 종목 pool을 marketCapGroup 기준으로 정렬/구간 선택하여 반환.
     * VirtualEtfService에서 sector ETF 구성 시 사용한다.
     */
    public List<String> getSectorConstituents(String sector, String marketCapGroup) {
        return getSectorConstituents(sector, marketCapGroup, null);
    }

    /**
     * (추가) asOfDate 기준 sector 종목 pool 반환.
     * <p>
     * 동작:
     *  1) sector 전체 종목 후보 추출
     *  2) asOfDate가 주어지면, 그 시점에 거래 가능한 종목만 1차 필터 (asOfDate ± 14일 일봉 데이터 존재 여부)
     *  3) (필터링된) 종목을 현재 카탈로그 시가총액으로 desc 정렬
     *  4) marketCapGroup(TOP/MID/SMALL)에 따라 구간 선택
     * <p>
     * 한계: historical 시가총액 데이터가 없으므로 정렬 기준은 "현재 시가총액"이지만,
     *       asOfDate 시점 미상장 종목은 풀에서 제외되므로 실용적인 근사로 동작.
     */
    public List<String> getSectorConstituents(String sector, String marketCapGroup, LocalDate asOfDate) {
        if (sector == null || sector.isBlank()) {
            return List.of();
        }
        List<ConstituentMeta> list = CATALOG.values().stream()
                .filter(m -> sector.equalsIgnoreCase(m.sector()))
                .sorted(Comparator.comparingDouble(ConstituentMeta::marketCap).reversed())
                .toList();
        if (list.isEmpty()) return List.of();

        // asOfDate 기준 거래 가능 종목만 필터링 (시작일 기준 종목 선택)
        List<ConstituentMeta> filtered = filterTradableAsOf(list, asOfDate);
        if (filtered.isEmpty()) return List.of();

        String group = marketCapGroup != null ? marketCapGroup.toUpperCase() : "TOP";
        int n = filtered.size();
        List<ConstituentMeta> selected;
        switch (group) {
            case "TOP" -> selected = filtered; // TOP은 상위부터 사용 (상위 20개는 호출 측에서 제한)
            case "SMALL" -> {
                int from = Math.max(0, n - 20);
                selected = filtered.subList(from, n);
            }
            case "MID" -> {
                int from = Math.max(0, (n - 20) / 2);
                int to = Math.min(n, from + 20);
                selected = filtered.subList(from, to);
            }
            default -> selected = filtered;
        }
        return selected.stream().map(ConstituentMeta::ticker).toList();
    }

    /**
     * industry 내 종목을 시가총액 desc 정렬 후 TOP/MID/SMALL 그룹별 10개 선정.
     * TOP=상위 10, MID=중간 10, SMALL=하위 10.
     */
    public List<String> getConstituents(String industry, String marketCapGroup) {
        return getConstituents(industry, marketCapGroup, null);
    }

    /**
     * (추가) asOfDate 기준 industry 종목 pool 반환.
     */
    public List<String> getConstituents(String industry, String marketCapGroup, LocalDate asOfDate) {
        if (industry == null || industry.isBlank()) return List.of();
        List<ConstituentMeta> list = CATALOG.values().stream()
                .filter(m -> industry.equalsIgnoreCase(m.industry()))
                .sorted(Comparator.comparingDouble(ConstituentMeta::marketCap).reversed())
                .toList();

        if (list.isEmpty()) {
            List<String> ext = externalIndustryCatalogService.getTickersByIndustryKey(industry);
            return ext != null ? ext : List.of();
        }

        // asOfDate 기준 거래 가능 종목만 필터링
        List<ConstituentMeta> filtered = filterTradableAsOf(list, asOfDate);
        if (filtered.isEmpty()) return List.of();
        if (filtered.size() < 7) return filtered.stream().map(ConstituentMeta::ticker).toList();

        String group = marketCapGroup != null ? marketCapGroup.toUpperCase() : "TOP";
        int n = filtered.size();
        List<ConstituentMeta> selected;
        switch (group) {
            case "TOP" -> selected = filtered.stream().limit(10).toList();
            case "SMALL" -> selected = filtered.stream().skip(Math.max(0, n - 10)).limit(10).toList();
            case "MID" -> {
                int from = Math.max(0, (n - 10) / 2);
                selected = filtered.stream().skip(from).limit(10).toList();
            }
            default -> selected = filtered.stream().limit(10).toList();
        }
        return selected.stream().map(ConstituentMeta::ticker).toList();
    }

    /**
     * asOfDate 기준 거래 가능 종목만 필터링.
     * asOfDate가 null이면 필터링 생략(현재 시점 기준 그대로 반환).
     * <p>
     * 판정 방법: asOfDate ± 14일 구간에 일봉(D1) 데이터가 1개 이상 존재하면 거래 가능.
     * 성능: MarketDataService 캐시를 활용하므로 동일 종목 반복 조회 시 비용 거의 0.
     */
    private List<ConstituentMeta> filterTradableAsOf(List<ConstituentMeta> candidates, LocalDate asOfDate) {
        if (asOfDate == null || candidates == null || candidates.isEmpty()) {
            return candidates != null ? candidates : List.of();
        }
        MarketDataService mds = marketDataServiceProvider.getIfAvailable();
        if (mds == null) {
            log.warn("[IndustryCatalog] MarketDataService 미주입. asOfDate 필터링 생략.");
            return candidates;
        }
        LocalDate from = asOfDate.minusDays(14);
        LocalDate to = asOfDate.plusDays(14);
        List<ConstituentMeta> kept = new ArrayList<>();
        List<String> dropped = new ArrayList<>();
        for (ConstituentMeta m : candidates) {
            try {
                var r = mds.load(m.ticker(), Timeframe.D1, from, to);
                boolean ok = r != null && r.bars() != null && !r.bars().isEmpty();
                if (ok) {
                    kept.add(m);
                } else {
                    dropped.add(m.ticker());
                }
            } catch (Exception e) {
                dropped.add(m.ticker());
            }
        }
        if (!dropped.isEmpty()) {
            log.info("[IndustryCatalog] asOfDate={} 미상장/데이터 없는 종목 제외: {}", asOfDate, dropped);
        }
        return kept;
    }

    public boolean hasIndustry(String industry) {
        if (industry == null || industry.isBlank()) return false;
        return CATALOG.values().stream().anyMatch(m -> industry.equalsIgnoreCase(m.industry()));
    }

    /**
     * 특정 sector 안에 해당 industry 가 존재하는지 여부.
     */
    public boolean hasIndustryInSector(String sector, String industry) {
        if (sector == null || sector.isBlank() || industry == null || industry.isBlank()) return false;
        return FallbackSectorIndustryCatalog.isValidIndustryValue(sector, industry);
    }

    /**
     * sector+industry(value) -> 사용자 표시 label 반환. 없으면 value 그대로 반환.
     */
    public String resolveIndustryLabel(String sector, String industryValue) {
        if (sector == null || sector.isBlank() || industryValue == null || industryValue.isBlank()) {
            return industryValue;
        }
        return FallbackSectorIndustryCatalog.resolveIndustryLabel(sector, industryValue);
    }

    private record ConstituentMeta(
            String ticker,
            String companyName,
            String sector,
            String industry,
            double marketCap,
            boolean tradable
    ) {}

    private static Map<String, ConstituentMeta> buildCatalog() {
        Map<String, ConstituentMeta> m = new LinkedHashMap<>();
        double b = 1e9;

        // === Technology: Semiconductors (시가총액 순) ===
        add(m, "NVDA", "Technology", "semiconductors", 2200 * b);
        add(m, "AMD", "Technology", "semiconductors", 280 * b);
        add(m, "AVGO", "Technology", "semiconductors", 260 * b);
        add(m, "INTC", "Technology", "semiconductors", 130 * b);
        add(m, "QCOM", "Technology", "semiconductors", 240 * b);
        add(m, "MU", "Technology", "semiconductors", 140 * b);
        add(m, "TXN", "Technology", "semiconductors", 180 * b);
        add(m, "ADI", "Technology", "semiconductors", 120 * b);
        add(m, "NXPI", "Technology", "semiconductors", 70 * b);
        add(m, "MCHP", "Technology", "semiconductors", 55 * b);
        add(m, "MRVL", "Technology", "semiconductors", 65 * b);
        add(m, "ON", "Technology", "semiconductors", 35 * b);
        add(m, "MPWR", "Technology", "semiconductors", 30 * b);
        add(m, "QRVO", "Technology", "semiconductors", 12 * b);
        add(m, "SWKS", "Technology", "semiconductors", 18 * b);

        // Semiconductor Equipment
        add(m, "ASML", "Technology", "semiconductor-equipment", 350 * b);
        add(m, "LRCX", "Technology", "semiconductor-equipment", 90 * b);
        add(m, "AMAT", "Technology", "semiconductor-equipment", 120 * b);
        add(m, "KLAC", "Technology", "semiconductor-equipment", 70 * b);
        add(m, "TER", "Technology", "semiconductor-equipment", 22 * b);
        add(m, "ONTO", "Technology", "semiconductor-equipment", 8 * b);
        add(m, "ACLS", "Technology", "semiconductor-equipment", 6 * b);
        add(m, "MKSI", "Technology", "semiconductor-equipment", 7 * b);
        add(m, "AMKR", "Technology", "semiconductor-equipment", 6 * b);

        // Software – Infrastructure
        add(m, "MSFT", "Technology", "software-infrastructure", 3200 * b);
        add(m, "ORCL", "Technology", "software-infrastructure", 400 * b);
        add(m, "ADBE", "Technology", "software-infrastructure", 220 * b);
        add(m, "CRM", "Technology", "software-infrastructure", 280 * b);
        add(m, "NOW", "Technology", "software-infrastructure", 180 * b);
        add(m, "SNOW", "Technology", "software-infrastructure", 55 * b);
        add(m, "MDB", "Technology", "software-infrastructure", 28 * b);
        add(m, "DDOG", "Technology", "software-infrastructure", 35 * b);
        add(m, "PANW", "Technology", "software-infrastructure", 120 * b);
        add(m, "FTNT", "Technology", "software-infrastructure", 45 * b);
        add(m, "ZS", "Technology", "software-infrastructure", 30 * b);
        add(m, "NET", "Technology", "software-infrastructure", 25 * b);
        add(m, "HUBS", "Technology", "software-infrastructure", 28 * b);
        add(m, "ESTC", "Technology", "software-infrastructure", 12 * b);

        // Software – Application
        add(m, "INTU", "Technology", "software-application", 150 * b);
        add(m, "ADSK", "Technology", "software-application", 50 * b);
        add(m, "TEAM", "Technology", "software-application", 40 * b);
        add(m, "SHOP", "Technology", "software-application", 70 * b);
        add(m, "SQ", "Technology", "software-application", 30 * b);
        add(m, "DOCU", "Technology", "software-application", 15 * b);
        add(m, "WDAY", "Technology", "software-application", 80 * b);
        add(m, "SAP", "Technology", "software-application", 220 * b);

        // Information Technology Services
        add(m, "ACN", "Technology", "information-technology-services", 200 * b);
        add(m, "IBM", "Technology", "information-technology-services", 160 * b);
        add(m, "DXC", "Technology", "information-technology-services", 5 * b);
        add(m, "EPAM", "Technology", "information-technology-services", 10 * b);

        // Communication Equipment
        add(m, "CSCO", "Technology", "communication-equipment", 220 * b);
        add(m, "ANET", "Technology", "communication-equipment", 70 * b);
        add(m, "MSI", "Technology", "communication-equipment", 40 * b);
        add(m, "JNPR", "Technology", "communication-equipment", 10 * b);
        add(m, "CIEN", "Technology", "communication-equipment", 7 * b);
        add(m, "NOK", "Technology", "communication-equipment", 20 * b);
        add(m, "ERIC", "Technology", "communication-equipment", 25 * b);
        add(m, "UI", "Technology", "communication-equipment", 5 * b);
        add(m, "CALX", "Technology", "communication-equipment", 3 * b);
        add(m, "COMM", "Technology", "communication-equipment", 2 * b);

        // Computer Hardware
        add(m, "DELL", "Technology", "computer-hardware", 50 * b);
        add(m, "HPQ", "Technology", "computer-hardware", 30 * b);
        add(m, "SMCI", "Technology", "computer-hardware", 20 * b);
        add(m, "WDC", "Technology", "computer-hardware", 15 * b);
        add(m, "NTAP", "Technology", "computer-hardware", 12 * b);
        add(m, "PSTG", "Technology", "computer-hardware", 10 * b);
        add(m, "STX", "Technology", "computer-hardware", 10 * b);
        add(m, "XRX", "Technology", "computer-hardware", 4 * b);
        add(m, "CRSR", "Technology", "computer-hardware", 2 * b);

        // Consumer Electronics
        add(m, "AAPL", "Technology", "consumer-electronics", 3000 * b);
        add(m, "SONY", "Technology", "consumer-electronics", 100 * b);
        add(m, "LOGI", "Technology", "consumer-electronics", 15 * b);
        add(m, "VZIO", "Technology", "consumer-electronics", 3 * b);
        add(m, "GRMN", "Technology", "consumer-electronics", 25 * b);
        add(m, "GPRO", "Technology", "consumer-electronics", 1.5 * b);
        add(m, "SONO", "Technology", "consumer-electronics", 2 * b);

        // Electronic Components
        add(m, "GLW", "Technology", "electronic-components", 25 * b);
        add(m, "TEL", "Technology", "electronic-components", 40 * b);
        add(m, "JBL", "Technology", "electronic-components", 12 * b);
        add(m, "FLEX", "Technology", "electronic-components", 10 * b);
        add(m, "SANM", "Technology", "electronic-components", 5 * b);
        add(m, "CTS", "Technology", "electronic-components", 3 * b);
        add(m, "PLXS", "Technology", "electronic-components", 3 * b);
        add(m, "VSH", "Technology", "electronic-components", 2 * b);

        // Information Technology Services (추가)
        add(m, "CDW", "Technology", "information-technology-services", 20 * b);
        add(m, "CTSH", "Technology", "information-technology-services", 80 * b);
        add(m, "IT", "Technology", "information-technology-services", 35 * b);
        add(m, "GIB", "Technology", "information-technology-services", 25 * b);
        add(m, "SNX", "Technology", "information-technology-services", 15 * b);
        add(m, "ARW", "Technology", "information-technology-services", 12 * b);
        add(m, "AVT", "Technology", "information-technology-services", 8 * b);
        add(m, "NSIT", "Technology", "information-technology-services", 5 * b);
        add(m, "WCC", "Technology", "information-technology-services", 10 * b);

        // Internet Content & Information (Communication Services)
        add(m, "GOOGL", "Communication Services", "internet-content-information", 2300 * b);
        add(m, "META", "Communication Services", "internet-content-information", 1300 * b);
        add(m, "SNAP", "Communication Services", "internet-content-information", 18 * b);
        add(m, "PINS", "Communication Services", "internet-content-information", 22 * b);
        add(m, "BIDU", "Communication Services", "internet-content-information", 35 * b);
        add(m, "BILI", "Communication Services", "internet-content-information", 5 * b);
        add(m, "YELP", "Communication Services", "internet-content-information", 2.5 * b);
        add(m, "MTCH", "Communication Services", "internet-content-information", 8 * b);
        add(m, "SPOT", "Communication Services", "internet-content-information", 65 * b);
        add(m, "RDDT", "Communication Services", "internet-content-information", 12 * b);
        add(m, "IAC", "Communication Services", "internet-content-information", 5 * b);
        add(m, "TKO", "Communication Services", "internet-content-information", 20 * b);

        // Drug Manufacturers – General (Healthcare)
        add(m, "LLY", "Healthcare", "drug-manufacturers-general", 700 * b);
        add(m, "JNJ", "Healthcare", "drug-manufacturers-general", 380 * b);
        add(m, "MRK", "Healthcare", "drug-manufacturers-general", 320 * b);
        add(m, "PFE", "Healthcare", "drug-manufacturers-general", 160 * b);
        add(m, "ABBV", "Healthcare", "drug-manufacturers-general", 320 * b);
        add(m, "BMY", "Healthcare", "drug-manufacturers-general", 100 * b);
        add(m, "GILD", "Healthcare", "drug-manufacturers-general", 95 * b);
        add(m, "AMGN", "Healthcare", "drug-manufacturers-general", 145 * b);
        add(m, "REGN", "Healthcare", "drug-manufacturers-general", 120 * b);
        add(m, "VRTX", "Healthcare", "drug-manufacturers-general", 130 * b);

        // Biotechnology (Healthcare)
        add(m, "ILMN", "Healthcare", "biotechnology", 30 * b);
        add(m, "CRSP", "Healthcare", "biotechnology", 5 * b);
        add(m, "EXEL", "Healthcare", "biotechnology", 7 * b);
        add(m, "TECH", "Healthcare", "biotechnology", 15 * b);
        add(m, "MRNA", "Healthcare", "biotechnology", 40 * b);
        add(m, "BIIB", "Healthcare", "biotechnology", 30 * b);
        add(m, "BNTX", "Healthcare", "biotechnology", 25 * b);
        add(m, "SGEN", "Healthcare", "biotechnology", 15 * b);

        // Medical Devices (Healthcare)
        add(m, "MDT", "Healthcare", "medical-devices", 110 * b);
        add(m, "SYK", "Healthcare", "medical-devices", 120 * b);
        add(m, "BSX", "Healthcare", "medical-devices", 80 * b);
        add(m, "ZBH", "Healthcare", "medical-devices", 25 * b);
        add(m, "ISRG", "Healthcare", "medical-devices", 160 * b);
        add(m, "ABT", "Healthcare", "medical-devices", 180 * b);
        add(m, "EW", "Healthcare", "medical-devices", 70 * b);

        // Diagnostics & Research (Healthcare)
        add(m, "TMO", "Healthcare", "diagnostics-research", 200 * b);
        add(m, "DHR", "Healthcare", "diagnostics-research", 180 * b);
        add(m, "IQV", "Healthcare", "diagnostics-research", 45 * b);
        add(m, "A", "Healthcare", "diagnostics-research", 35 * b);
        add(m, "ILMN", "Healthcare", "diagnostics-research", 30 * b);
        add(m, "MRVI", "Healthcare", "diagnostics-research", 8 * b);
        add(m, "LH", "Healthcare", "diagnostics-research", 55 * b);

        // Healthcare Plans
        add(m, "UNH", "Healthcare", "healthcare-plans", 450 * b);
        add(m, "CI", "Healthcare", "healthcare-plans", 80 * b);
        add(m, "ELV", "Healthcare", "healthcare-plans", 120 * b);
        add(m, "HUM", "Healthcare", "healthcare-plans", 50 * b);
        add(m, "CNC", "Healthcare", "healthcare-plans", 20 * b);
        add(m, "MOH", "Healthcare", "healthcare-plans", 15 * b);
        add(m, "OSCR", "Healthcare", "healthcare-plans", 5 * b);

        // Drug Manufacturers – Specialty
        add(m, "REGN", "Healthcare", "drug-manufacturers-specialty", 120 * b);
        add(m, "VRTX", "Healthcare", "drug-manufacturers-specialty", 130 * b);
        add(m, "BIIB", "Healthcare", "drug-manufacturers-specialty", 30 * b);
        add(m, "GILD", "Healthcare", "drug-manufacturers-specialty", 95 * b);
        add(m, "BMRN", "Healthcare", "drug-manufacturers-specialty", 18 * b);
        add(m, "INCY", "Healthcare", "drug-manufacturers-specialty", 12 * b);
        add(m, "ALNY", "Healthcare", "drug-manufacturers-specialty", 25 * b);

        // Healthcare Providers
        add(m, "HCA", "Healthcare", "healthcare-providers", 90 * b);
        add(m, "UHS", "Healthcare", "healthcare-providers", 12 * b);
        add(m, "THC", "Healthcare", "healthcare-providers", 8 * b);
        add(m, "SEM", "Healthcare", "healthcare-providers", 6 * b);
        add(m, "EHC", "Healthcare", "healthcare-providers", 25 * b);
        add(m, "DGX", "Healthcare", "healthcare-providers", 18 * b);
        add(m, "ACHC", "Healthcare", "healthcare-providers", 10 * b);

        // Medical Distribution
        add(m, "MCK", "Healthcare", "medical-distribution", 60 * b);
        add(m, "CAH", "Healthcare", "medical-distribution", 25 * b);
        add(m, "ABC", "Healthcare", "medical-distribution", 45 * b);
        add(m, "PDCO", "Healthcare", "medical-distribution", 1.5 * b);
        add(m, "HSIC", "Healthcare", "medical-distribution", 3 * b);
        add(m, "WST", "Healthcare", "medical-distribution", 15 * b);
        add(m, "XRAY", "Healthcare", "medical-distribution", 4 * b);

        // Financial Services: Banks – Diversified
        add(m, "JPM", "Financial Services", "banks-diversified", 500 * b);
        add(m, "BAC", "Financial Services", "banks-diversified", 320 * b);
        add(m, "WFC", "Financial Services", "banks-diversified", 240 * b);
        add(m, "C", "Financial Services", "banks-diversified", 120 * b);
        add(m, "GS", "Financial Services", "banks-diversified", 160 * b);
        add(m, "MS", "Financial Services", "banks-diversified", 150 * b);
        add(m, "HSBC", "Financial Services", "banks-diversified", 140 * b);

        // Financial Services: Banks – Regional
        add(m, "PNC", "Financial Services", "banks-regional", 65 * b);
        add(m, "TFC", "Financial Services", "banks-regional", 55 * b);
        add(m, "USB", "Financial Services", "banks-regional", 70 * b);
        add(m, "SCHW", "Financial Services", "banks-regional", 110 * b);
        add(m, "FITB", "Financial Services", "banks-regional", 25 * b);
        add(m, "KEY", "Financial Services", "banks-regional", 15 * b);
        add(m, "RF", "Financial Services", "banks-regional", 18 * b);

        // Financial Services: Asset Management
        add(m, "BLK", "Financial Services", "asset-management", 120 * b);
        add(m, "BX", "Financial Services", "asset-management", 140 * b);
        add(m, "KKR", "Financial Services", "asset-management", 90 * b);
        add(m, "BEN", "Financial Services", "asset-management", 20 * b);
        add(m, "TROW", "Financial Services", "asset-management", 18 * b);
        add(m, "APO", "Financial Services", "asset-management", 70 * b);
        add(m, "CG", "Financial Services", "asset-management", 12 * b);

        // Financial Services: Capital Markets
        add(m, "CME", "Financial Services", "capital-markets", 80 * b);
        add(m, "ICE", "Financial Services", "capital-markets", 70 * b);
        add(m, "NDAQ", "Financial Services", "capital-markets", 35 * b);
        add(m, "SPGI", "Financial Services", "capital-markets", 150 * b);
        add(m, "MCO", "Financial Services", "capital-markets", 80 * b);
        add(m, "MKTX", "Financial Services", "capital-markets", 8 * b);
        add(m, "CBOE", "Financial Services", "capital-markets", 20 * b);

        // Financial Services: Financial Data & Exchanges
        add(m, "SPGI", "Financial Services", "financial-data-exchanges", 150 * b);
        add(m, "MCO", "Financial Services", "financial-data-exchanges", 80 * b);
        add(m, "CME", "Financial Services", "financial-data-exchanges", 80 * b);
        add(m, "ICE", "Financial Services", "financial-data-exchanges", 70 * b);
        add(m, "NDAQ", "Financial Services", "financial-data-exchanges", 35 * b);
        add(m, "MSCI", "Financial Services", "financial-data-exchanges", 60 * b);
        add(m, "LSEG", "Financial Services", "financial-data-exchanges", 70 * b);

        // Financial Services: Insurance – Life
        add(m, "MET", "Financial Services", "insurance-life", 45 * b);
        add(m, "PRU", "Financial Services", "insurance-life", 40 * b);
        add(m, "AIG", "Financial Services", "insurance-life", 50 * b);
        add(m, "AFL", "Financial Services", "insurance-life", 45 * b);
        add(m, "LNC", "Financial Services", "insurance-life", 7 * b);
        add(m, "UNM", "Financial Services", "insurance-life", 10 * b);
        add(m, "GL", "Financial Services", "insurance-life", 12 * b);

        // Financial Services: Insurance – Property & Casualty
        add(m, "PGR", "Financial Services", "insurance-property-casualty", 150 * b);
        add(m, "TRV", "Financial Services", "insurance-property-casualty", 40 * b);
        add(m, "ALL", "Financial Services", "insurance-property-casualty", 35 * b);
        add(m, "CB", "Financial Services", "insurance-property-casualty", 110 * b);
        add(m, "AIZ", "Financial Services", "insurance-property-casualty", 3 * b);
        add(m, "WRB", "Financial Services", "insurance-property-casualty", 25 * b);
        add(m, "RE", "Financial Services", "insurance-property-casualty", 12 * b);

        // Financial Services: Credit Services
        add(m, "V", "Financial Services", "credit-services", 550 * b);
        add(m, "MA", "Financial Services", "credit-services", 450 * b);
        add(m, "AXP", "Financial Services", "credit-services", 160 * b);
        add(m, "COF", "Financial Services", "credit-services", 45 * b);
        add(m, "DFS", "Financial Services", "credit-services", 35 * b);
        add(m, "PYPL", "Financial Services", "credit-services", 65 * b);
        add(m, "SQ", "Financial Services", "credit-services", 30 * b);

        // Consumer Cyclical: Auto Parts
        add(m, "ORLY", "Consumer Cyclical", "auto-parts", 55 * b);
        add(m, "AZO", "Consumer Cyclical", "auto-parts", 60 * b);
        add(m, "AAP", "Consumer Cyclical", "auto-parts", 3 * b);
        add(m, "BWA", "Consumer Cyclical", "auto-parts", 8 * b);
        add(m, "GT", "Consumer Cyclical", "auto-parts", 4 * b);
        add(m, "MGA", "Consumer Cyclical", "auto-parts", 20 * b);
        add(m, "DORM", "Consumer Cyclical", "auto-parts", 3 * b);

        // Consumer Cyclical: Homebuilding
        add(m, "DHI", "Consumer Cyclical", "homebuilding", 50 * b);
        add(m, "LEN", "Consumer Cyclical", "homebuilding", 40 * b);
        add(m, "PHM", "Consumer Cyclical", "homebuilding", 25 * b);
        add(m, "NVR", "Consumer Cyclical", "homebuilding", 20 * b);
        add(m, "TOL", "Consumer Cyclical", "homebuilding", 10 * b);
        add(m, "KBH", "Consumer Cyclical", "homebuilding", 6 * b);
        add(m, "MTH", "Consumer Cyclical", "homebuilding", 5 * b);

        // Consumer Cyclical: Residential Construction
        add(m, "HD", "Consumer Cyclical", "residential-construction", 350 * b);
        add(m, "LOW", "Consumer Cyclical", "residential-construction", 140 * b);
        add(m, "MAS", "Consumer Cyclical", "residential-construction", 20 * b);
        add(m, "JCI", "Consumer Cyclical", "residential-construction", 60 * b);
        add(m, "BLDR", "Consumer Cyclical", "residential-construction", 20 * b);
        add(m, "TREX", "Consumer Cyclical", "residential-construction", 12 * b);
        add(m, "POOL", "Consumer Cyclical", "residential-construction", 15 * b);

        // Consumer Cyclical: Travel Services
        add(m, "BKNG", "Consumer Cyclical", "travel-services", 120 * b);
        add(m, "EXPE", "Consumer Cyclical", "travel-services", 20 * b);
        add(m, "TRIP", "Consumer Cyclical", "travel-services", 2 * b);
        add(m, "ABNB", "Consumer Cyclical", "travel-services", 90 * b);
        add(m, "TCOM", "Consumer Cyclical", "travel-services", 15 * b);
        add(m, "MMYT", "Consumer Cyclical", "travel-services", 3 * b);
        add(m, "EDR", "Consumer Cyclical", "travel-services", 10 * b);

        // Consumer Cyclical: Lodging (Hotels)
        add(m, "MAR", "Consumer Cyclical", "lodging-hotels", 70 * b);
        add(m, "HLT", "Consumer Cyclical", "lodging-hotels", 50 * b);
        add(m, "H", "Consumer Cyclical", "lodging-hotels", 15 * b);
        add(m, "IHG", "Consumer Cyclical", "lodging-hotels", 12 * b);
        add(m, "WH", "Consumer Cyclical", "lodging-hotels", 10 * b);
        add(m, "CHH", "Consumer Cyclical", "lodging-hotels", 8 * b);
        add(m, "AHT", "Consumer Cyclical", "lodging-hotels", 1 * b);

        // Consumer Cyclical: Restaurants
        add(m, "MCD", "Consumer Cyclical", "restaurants", 220 * b);
        add(m, "SBUX", "Consumer Cyclical", "restaurants", 110 * b);
        add(m, "YUM", "Consumer Cyclical", "restaurants", 35 * b);
        add(m, "CMG", "Consumer Cyclical", "restaurants", 80 * b);
        add(m, "DPZ", "Consumer Cyclical", "restaurants", 20 * b);
        add(m, "QSR", "Consumer Cyclical", "restaurants", 25 * b);
        add(m, "WEN", "Consumer Cyclical", "restaurants", 4 * b);

        // Consumer Cyclical: Specialty Retail
        add(m, "AMZN", "Consumer Cyclical", "specialty-retail", 1900 * b);
        add(m, "TSCO", "Consumer Cyclical", "specialty-retail", 15 * b);
        add(m, "BBY", "Consumer Cyclical", "specialty-retail", 25 * b);
        add(m, "DKS", "Consumer Cyclical", "specialty-retail", 20 * b);
        add(m, "ULTA", "Consumer Cyclical", "specialty-retail", 25 * b);
        add(m, "ANF", "Consumer Cyclical", "specialty-retail", 8 * b);
        add(m, "GPS", "Consumer Cyclical", "specialty-retail", 6 * b);

        // Consumer Defensive: Discount Stores
        add(m, "WMT", "Consumer Defensive", "discount-stores", 520 * b);
        add(m, "COST", "Consumer Defensive", "discount-stores", 350 * b);
        add(m, "TGT", "Consumer Defensive", "discount-stores", 70 * b);
        add(m, "DG", "Consumer Defensive", "discount-stores", 35 * b);
        add(m, "DLTR", "Consumer Defensive", "discount-stores", 25 * b);
        add(m, "BURL", "Consumer Defensive", "discount-stores", 15 * b);
        add(m, "FIVE", "Consumer Defensive", "discount-stores", 5 * b);

        // Consumer Defensive: Grocery Stores
        add(m, "KR", "Consumer Defensive", "grocery-stores", 35 * b);
        add(m, "ACI", "Consumer Defensive", "grocery-stores", 20 * b);
        add(m, "SFM", "Consumer Defensive", "grocery-stores", 4 * b);
        add(m, "WBA", "Consumer Defensive", "grocery-stores", 20 * b);
        add(m, "TSEM", "Consumer Defensive", "grocery-stores", 4 * b);
        add(m, "IMKTA", "Consumer Defensive", "grocery-stores", 1 * b);
        add(m, "GO", "Consumer Defensive", "grocery-stores", 1 * b);

        // Consumer Defensive: Packaged Foods
        add(m, "KHC", "Consumer Defensive", "packaged-foods", 40 * b);
        add(m, "GIS", "Consumer Defensive", "packaged-foods", 40 * b);
        add(m, "K", "Consumer Defensive", "packaged-foods", 25 * b);
        add(m, "CPB", "Consumer Defensive", "packaged-foods", 15 * b);
        add(m, "CAG", "Consumer Defensive", "packaged-foods", 10 * b);
        add(m, "HSY", "Consumer Defensive", "packaged-foods", 40 * b);
        add(m, "SJM", "Consumer Defensive", "packaged-foods", 12 * b);

        // Consumer Defensive: Beverages – Non-Alcoholic
        add(m, "KO", "Consumer Defensive", "beverages-non-alcoholic", 260 * b);
        add(m, "PEP", "Consumer Defensive", "beverages-non-alcoholic", 240 * b);
        add(m, "KDP", "Consumer Defensive", "beverages-non-alcoholic", 50 * b);
        add(m, "MNST", "Consumer Defensive", "beverages-non-alcoholic", 60 * b);
        add(m, "CELH", "Consumer Defensive", "beverages-non-alcoholic", 20 * b);
        add(m, "FIZZ", "Consumer Defensive", "beverages-non-alcoholic", 5 * b);
        add(m, "PRMW", "Consumer Defensive", "beverages-non-alcoholic", 2 * b);

        // Consumer Defensive: Beverages – Brewers
        add(m, "BUD", "Consumer Defensive", "beverages-brewers", 100 * b);
        add(m, "TAP", "Consumer Defensive", "beverages-brewers", 8 * b);
        add(m, "SAM", "Consumer Defensive", "beverages-brewers", 4 * b);
        add(m, "HEINY", "Consumer Defensive", "beverages-brewers", 60 * b);
        add(m, "STZ", "Consumer Defensive", "beverages-brewers", 45 * b);
        add(m, "DEO", "Consumer Defensive", "beverages-brewers", 90 * b);
        add(m, "CCU", "Consumer Defensive", "beverages-brewers", 10 * b);

        // Consumer Defensive: Household & Personal Products
        add(m, "PG", "Consumer Defensive", "household-personal-products", 360 * b);
        add(m, "CL", "Consumer Defensive", "household-personal-products", 70 * b);
        add(m, "KMB", "Consumer Defensive", "household-personal-products", 45 * b);
        add(m, "EL", "Consumer Defensive", "household-personal-products", 30 * b);
        add(m, "CHD", "Consumer Defensive", "household-personal-products", 25 * b);
        add(m, "CLX", "Consumer Defensive", "household-personal-products", 20 * b);
        add(m, "COTY", "Consumer Defensive", "household-personal-products", 12 * b);

        // Consumer Defensive: Tobacco
        add(m, "MO", "Consumer Defensive", "tobacco", 75 * b);
        add(m, "PM", "Consumer Defensive", "tobacco", 150 * b);
        add(m, "BTI", "Consumer Defensive", "tobacco", 80 * b);
        add(m, "IMBBY", "Consumer Defensive", "tobacco", 60 * b);
        add(m, "UVV", "Consumer Defensive", "tobacco", 3 * b);
        add(m, "TPB", "Consumer Defensive", "tobacco", 1 * b);
        add(m, "VGR", "Consumer Defensive", "tobacco", 2 * b);

        // Energy: Oil & Gas Midstream
        add(m, "KMI", "Energy", "oil-gas-midstream", 40 * b);
        add(m, "WMB", "Energy", "oil-gas-midstream", 50 * b);
        add(m, "OKE", "Energy", "oil-gas-midstream", 40 * b);
        add(m, "EPD", "Energy", "oil-gas-midstream", 60 * b);
        add(m, "ET", "Energy", "oil-gas-midstream", 30 * b);
        add(m, "MPLX", "Energy", "oil-gas-midstream", 25 * b);
        add(m, "PAA", "Energy", "oil-gas-midstream", 10 * b);

        // Energy: Oil & Gas Refining & Marketing
        add(m, "VLO", "Energy", "oil-gas-refining-marketing", 45 * b);
        add(m, "MPC", "Energy", "oil-gas-refining-marketing", 55 * b);
        add(m, "PSX", "Energy", "oil-gas-refining-marketing", 45 * b);
        add(m, "DK", "Energy", "oil-gas-refining-marketing", 20 * b);
        add(m, "PBF", "Energy", "oil-gas-refining-marketing", 5 * b);
        add(m, "HFC", "Energy", "oil-gas-refining-marketing", 6 * b);
        add(m, "CVR", "Energy", "oil-gas-refining-marketing", 2 * b);

        // Energy: Thermal Coal
        add(m, "BTU", "Energy", "thermal-coal", 6 * b);
        add(m, "ARLP", "Energy", "thermal-coal", 4 * b);
        add(m, "CEIX", "Energy", "thermal-coal", 2 * b);
        add(m, "AMR", "Energy", "thermal-coal", 6 * b);
        add(m, "HCC", "Energy", "thermal-coal", 1.5 * b);
        add(m, "ARCH", "Energy", "thermal-coal", 5 * b);
        add(m, "NACCO", "Energy", "thermal-coal", 1 * b);

        // Energy: Uranium
        add(m, "CCJ", "Energy", "uranium", 20 * b);
        add(m, "UEC", "Energy", "uranium", 4 * b);
        add(m, "UUUU", "Energy", "uranium", 2 * b);
        add(m, "NXE", "Energy", "uranium", 3 * b);
        add(m, "DNN", "Energy", "uranium", 2 * b);
        add(m, "URNM", "Energy", "uranium", 2 * b);
        add(m, "URA", "Energy", "uranium", 3 * b);

        // Industrials: Industrial Machinery
        add(m, "CAT", "Industrials", "industrial-machinery", 180 * b);
        add(m, "DE", "Industrials", "industrial-machinery", 120 * b);
        add(m, "ETN", "Industrials", "industrial-machinery", 120 * b);
        add(m, "EMR", "Industrials", "industrial-machinery", 70 * b);
        add(m, "PH", "Industrials", "industrial-machinery", 60 * b);
        add(m, "ROK", "Industrials", "industrial-machinery", 30 * b);
        add(m, "DOV", "Industrials", "industrial-machinery", 25 * b);

        // Industrials: Farm & Heavy Equipment
        add(m, "DE", "Industrials", "farm-heavy-equipment", 120 * b);
        add(m, "CAT", "Industrials", "farm-heavy-equipment", 180 * b);
        add(m, "CNH", "Industrials", "farm-heavy-equipment", 15 * b);
        add(m, "AGCO", "Industrials", "farm-heavy-equipment", 10 * b);
        add(m, "PCAR", "Industrials", "farm-heavy-equipment", 45 * b);
        add(m, "OSK", "Industrials", "farm-heavy-equipment", 8 * b);
        add(m, "TTC", "Industrials", "farm-heavy-equipment", 7 * b);

        // Industrials: Electrical Equipment
        add(m, "ETN", "Industrials", "electrical-equipment", 120 * b);
        add(m, "EMR", "Industrials", "electrical-equipment", 70 * b);
        add(m, "HUBB", "Industrials", "electrical-equipment", 18 * b);
        add(m, "IR", "Industrials", "electrical-equipment", 35 * b);
        add(m, "AME", "Industrials", "electrical-equipment", 40 * b);
        add(m, "GNRC", "Industrials", "electrical-equipment", 8 * b);
        add(m, "ROK", "Industrials", "electrical-equipment", 30 * b);

        // Industrials: Engineering & Construction
        add(m, "ACM", "Industrials", "engineering-construction", 15 * b);
        add(m, "FLR", "Industrials", "engineering-construction", 18 * b);
        add(m, "J", "Industrials", "engineering-construction", 20 * b);
        add(m, "PWR", "Industrials", "engineering-construction", 60 * b);
        add(m, "FIX", "Industrials", "engineering-construction", 10 * b);
        add(m, "KBR", "Industrials", "engineering-construction", 8 * b);
        add(m, "MTZ", "Industrials", "engineering-construction", 6 * b);

        // Industrials: Integrated Freight & Logistics
        add(m, "UPS", "Industrials", "integrated-freight-logistics", 140 * b);
        add(m, "FDX", "Industrials", "integrated-freight-logistics", 70 * b);
        add(m, "EXPD", "Industrials", "integrated-freight-logistics", 25 * b);
        add(m, "CHRW", "Industrials", "integrated-freight-logistics", 10 * b);
        add(m, "JBHT", "Industrials", "integrated-freight-logistics", 20 * b);
        add(m, "KNX", "Industrials", "integrated-freight-logistics", 5 * b);
        add(m, "XPO", "Industrials", "integrated-freight-logistics", 10 * b);

        // Industrials: Railroads
        add(m, "UNP", "Industrials", "railroads", 160 * b);
        add(m, "CSX", "Industrials", "railroads", 70 * b);
        add(m, "NSC", "Industrials", "railroads", 55 * b);
        add(m, "CP", "Industrials", "railroads", 90 * b);
        add(m, "CNI", "Industrials", "railroads", 90 * b);
        add(m, "KSU", "Industrials", "railroads", 20 * b);
        add(m, "GWR", "Industrials", "railroads", 1 * b);

        // Utilities: Regulated Electric
        add(m, "NEE", "Utilities", "utilities-regulated-electric", 150 * b);
        add(m, "DUK", "Utilities", "utilities-regulated-electric", 80 * b);
        add(m, "SO", "Utilities", "utilities-regulated-electric", 70 * b);
        add(m, "D", "Utilities", "utilities-regulated-electric", 45 * b);
        add(m, "AEP", "Utilities", "utilities-regulated-electric", 50 * b);
        add(m, "EXC", "Utilities", "utilities-regulated-electric", 45 * b);
        add(m, "XEL", "Utilities", "utilities-regulated-electric", 35 * b);

        // Utilities: Regulated Gas
        add(m, "NI", "Utilities", "utilities-regulated-gas", 15 * b);
        add(m, "SWX", "Utilities", "utilities-regulated-gas", 4 * b);
        add(m, "NJR", "Utilities", "utilities-regulated-gas", 4 * b);
        add(m, "ONE", "Utilities", "utilities-regulated-gas", 20 * b);
        add(m, "WEC", "Utilities", "utilities-regulated-gas", 25 * b);
        add(m, "ATO", "Utilities", "utilities-regulated-gas", 20 * b);
        add(m, "OGS", "Utilities", "utilities-regulated-gas", 2 * b);

        // Utilities: Regulated Water
        add(m, "AWK", "Utilities", "utilities-regulated-water", 30 * b);
        add(m, "WTRG", "Utilities", "utilities-regulated-water", 12 * b);
        add(m, "CWT", "Utilities", "utilities-regulated-water", 3 * b);
        add(m, "SJW", "Utilities", "utilities-regulated-water", 2 * b);
        add(m, "YORW", "Utilities", "utilities-regulated-water", 1 * b);
        add(m, "MSEX", "Utilities", "utilities-regulated-water", 2 * b);
        add(m, "AWR", "Utilities", "utilities-regulated-water", 4 * b);

        // Utilities: Diversified
        add(m, "SRE", "Utilities", "utilities-diversified", 60 * b);
        add(m, "PEG", "Utilities", "utilities-diversified", 35 * b);
        add(m, "ED", "Utilities", "utilities-diversified", 30 * b);
        add(m, "EIX", "Utilities", "utilities-diversified", 25 * b);
        add(m, "PCG", "Utilities", "utilities-diversified", 35 * b);
        add(m, "AES", "Utilities", "utilities-diversified", 20 * b);
        add(m, "PPL", "Utilities", "utilities-diversified", 20 * b);

        // Utilities: Independent Power Producers
        add(m, "VST", "Utilities", "independent-power-producers", 25 * b);
        add(m, "NRG", "Utilities", "independent-power-producers", 20 * b);
        add(m, "CQP", "Utilities", "independent-power-producers", 12 * b);
        add(m, "CEG", "Utilities", "independent-power-producers", 40 * b);
        add(m, "TLN", "Utilities", "independent-power-producers", 8 * b);
        add(m, "SBSW", "Utilities", "independent-power-producers", 5 * b);
        add(m, "BE", "Utilities", "independent-power-producers", 10 * b);

        // Utilities: Renewable Utilities
        add(m, "NEE", "Utilities", "renewable-utilities", 150 * b);
        add(m, "BEPC", "Utilities", "renewable-utilities", 12 * b);
        add(m, "CWEN", "Utilities", "renewable-utilities", 7 * b);
        add(m, "ORA", "Utilities", "renewable-utilities", 9 * b);
        add(m, "AES", "Utilities", "renewable-utilities", 20 * b);
        add(m, "ENIC", "Utilities", "renewable-utilities", 5 * b);
        add(m, "BEP", "Utilities", "renewable-utilities", 12 * b);

        // Real Estate: REIT – Retail
        add(m, "SPG", "Real Estate", "reit-retail", 60 * b);
        add(m, "KIM", "Real Estate", "reit-retail", 12 * b);
        add(m, "FRT", "Real Estate", "reit-retail", 8 * b);
        add(m, "REG", "Real Estate", "reit-retail", 9 * b);
        add(m, "O", "Real Estate", "reit-retail", 40 * b);
        add(m, "NNN", "Real Estate", "reit-retail", 6 * b);
        add(m, "BRX", "Real Estate", "reit-retail", 5 * b);

        // Real Estate: REIT – Residential
        add(m, "AVB", "Real Estate", "reit-residential", 30 * b);
        add(m, "EQR", "Real Estate", "reit-residential", 25 * b);
        add(m, "ESS", "Real Estate", "reit-residential", 12 * b);
        add(m, "MAA", "Real Estate", "reit-residential", 18 * b);
        add(m, "UDR", "Real Estate", "reit-residential", 12 * b);
        add(m, "CPT", "Real Estate", "reit-residential", 10 * b);
        add(m, "INVH", "Real Estate", "reit-residential", 40 * b);

        // Real Estate: REIT – Industrial
        add(m, "PLD", "Real Estate", "reit-industrial", 120 * b);
        add(m, "DRE", "Real Estate", "reit-industrial", 20 * b);
        add(m, "FR", "Real Estate", "reit-industrial", 25 * b);
        add(m, "STAG", "Real Estate", "reit-industrial", 6 * b);
        add(m, "TRNO", "Real Estate", "reit-industrial", 8 * b);
        add(m, "EGP", "Real Estate", "reit-industrial", 12 * b);
        add(m, "REXR", "Real Estate", "reit-industrial", 10 * b);

        // Real Estate: REIT – Office
        add(m, "BXP", "Real Estate", "reit-office", 10 * b);
        add(m, "VNO", "Real Estate", "reit-office", 6 * b);
        add(m, "SLG", "Real Estate", "reit-office", 3 * b);
        add(m, "HIW", "Real Estate", "reit-office", 3 * b);
        add(m, "CUZ", "Real Estate", "reit-office", 4 * b);
        add(m, "KRC", "Real Estate", "reit-office", 3 * b);
        add(m, "PGRE", "Real Estate", "reit-office", 2 * b);

        // Real Estate: REIT – Healthcare
        add(m, "WELL", "Real Estate", "reit-healthcare", 65 * b);
        add(m, "VTR", "Real Estate", "reit-healthcare", 20 * b);
        add(m, "OHI", "Real Estate", "reit-healthcare", 15 * b);
        add(m, "PEAK", "Real Estate", "reit-healthcare", 10 * b);
        add(m, "DOC", "Real Estate", "reit-healthcare", 3 * b);
        add(m, "HR", "Real Estate", "reit-healthcare", 3 * b);
        add(m, "CTRE", "Real Estate", "reit-healthcare", 4 * b);

        // Real Estate: Real Estate Services
        add(m, "CBRE", "Real Estate", "real-estate-services", 80 * b);
        add(m, "JLL", "Real Estate", "real-estate-services", 20 * b);
        add(m, "Z", "Real Estate", "real-estate-services", 15 * b);
        add(m, "RDFN", "Real Estate", "real-estate-services", 4 * b);
        add(m, "OPEN", "Real Estate", "real-estate-services", 2 * b);
        add(m, "EXPI", "Real Estate", "real-estate-services", 2 * b);
        add(m, "CSGP", "Real Estate", "real-estate-services", 20 * b);

        // Basic Materials: Specialty Chemicals
        add(m, "LIN", "Basic Materials", "specialty-chemicals", 180 * b);
        add(m, "APD", "Basic Materials", "specialty-chemicals", 60 * b);
        add(m, "DD", "Basic Materials", "specialty-chemicals", 40 * b);
        add(m, "SHW", "Basic Materials", "specialty-chemicals", 90 * b);
        add(m, "ECL", "Basic Materials", "specialty-chemicals", 55 * b);
        add(m, "ALB", "Basic Materials", "specialty-chemicals", 15 * b);
        add(m, "CE", "Basic Materials", "specialty-chemicals", 10 * b);

        // Basic Materials: Agricultural Inputs
        add(m, "NTR", "Basic Materials", "agricultural-inputs", 50 * b);
        add(m, "MOS", "Basic Materials", "agricultural-inputs", 25 * b);
        add(m, "CF", "Basic Materials", "agricultural-inputs", 40 * b);
        add(m, "FMC", "Basic Materials", "agricultural-inputs", 12 * b);
        add(m, "CTVA", "Basic Materials", "agricultural-inputs", 60 * b);
        add(m, "IPI", "Basic Materials", "agricultural-inputs", 2 * b);
        add(m, "UAN", "Basic Materials", "agricultural-inputs", 1 * b);

        // Basic Materials: Steel
        add(m, "NUE", "Basic Materials", "steel", 45 * b);
        add(m, "STLD", "Basic Materials", "steel", 15 * b);
        add(m, "X", "Basic Materials", "steel", 8 * b);
        add(m, "CLF", "Basic Materials", "steel", 8 * b);
        add(m, "MT", "Basic Materials", "steel", 25 * b);
        add(m, "RS", "Basic Materials", "steel", 25 * b);
        add(m, "GGB", "Basic Materials", "steel", 8 * b);

        // Basic Materials: Aluminum
        add(m, "AA", "Basic Materials", "aluminum", 10 * b);
        add(m, "CENX", "Basic Materials", "aluminum", 3 * b);
        add(m, "ACH", "Basic Materials", "aluminum", 8 * b);
        add(m, "KALU", "Basic Materials", "aluminum", 1.5 * b);
        add(m, "HYMTF", "Basic Materials", "aluminum", 25 * b);
        add(m, "ALUM", "Basic Materials", "aluminum", 1 * b);
        add(m, "APD", "Basic Materials", "aluminum", 60 * b);

        // Basic Materials: Gold
        add(m, "NEM", "Basic Materials", "gold", 50 * b);
        add(m, "GOLD", "Basic Materials", "gold", 30 * b);
        add(m, "AEM", "Basic Materials", "gold", 25 * b);
        add(m, "WPM", "Basic Materials", "gold", 30 * b);
        add(m, "FNV", "Basic Materials", "gold", 25 * b);
        add(m, "KGC", "Basic Materials", "gold", 10 * b);
        add(m, "AU", "Basic Materials", "gold", 10 * b);

        // Basic Materials: Paper & Paper Products
        add(m, "IP", "Basic Materials", "paper-paper-products", 15 * b);
        add(m, "PKG", "Basic Materials", "paper-paper-products", 25 * b);
        add(m, "WRK", "Basic Materials", "paper-paper-products", 20 * b);
        add(m, "SEE", "Basic Materials", "paper-paper-products", 12 * b);
        add(m, "CCK", "Basic Materials", "paper-paper-products", 12 * b);
        add(m, "GPK", "Basic Materials", "paper-paper-products", 3 * b);
        add(m, "RKT", "Basic Materials", "paper-paper-products", 2 * b);

        // Communication Services: Telecom Services
        add(m, "VZ", "Communication Services", "telecom-services", 180 * b);
        add(m, "T", "Communication Services", "telecom-services", 110 * b);
        add(m, "TMUS", "Communication Services", "telecom-services", 180 * b);
        add(m, "CHTR", "Communication Services", "telecom-services", 60 * b);
        add(m, "CMCSA", "Communication Services", "telecom-services", 170 * b);
        add(m, "VOD", "Communication Services", "telecom-services", 25 * b);
        add(m, "AMX", "Communication Services", "telecom-services", 35 * b);

        // Communication Services: Entertainment
        add(m, "NFLX", "Communication Services", "entertainment", 250 * b);
        add(m, "DIS", "Communication Services", "entertainment", 180 * b);
        add(m, "WBD", "Communication Services", "entertainment", 20 * b);
        add(m, "PARA", "Communication Services", "entertainment", 10 * b);
        add(m, "SONY", "Communication Services", "entertainment", 100 * b);
        add(m, "FOX", "Communication Services", "entertainment", 20 * b);
        add(m, "FOXA", "Communication Services", "entertainment", 20 * b);

        // Communication Services: Broadcasting
        add(m, "NWSA", "Communication Services", "broadcasting", 12 * b);
        add(m, "NWS", "Communication Services", "broadcasting", 12 * b);
        add(m, "SIRI", "Communication Services", "broadcasting", 6 * b);
        add(m, "ROKU", "Communication Services", "broadcasting", 8 * b);
        add(m, "IHRT", "Communication Services", "broadcasting", 2 * b);
        add(m, "SBGI", "Communication Services", "broadcasting", 1 * b);
        add(m, "TGNA", "Communication Services", "broadcasting", 2 * b);

        // Communication Services: Advertising Agencies
        add(m, "OMC", "Communication Services", "advertising-agencies", 18 * b);
        add(m, "IPG", "Communication Services", "advertising-agencies", 10 * b);
        add(m, "WPP", "Communication Services", "advertising-agencies", 10 * b);
        add(m, "PUBGY", "Communication Services", "advertising-agencies", 12 * b);
        add(m, "S4MC", "Communication Services", "advertising-agencies", 1 * b);
        add(m, "CRTO", "Communication Services", "advertising-agencies", 2 * b);
        add(m, "TTD", "Communication Services", "advertising-agencies", 40 * b);

        // Communication Services: Electronic Gaming & Multimedia
        add(m, "EA", "Communication Services", "electronic-gaming-multimedia", 40 * b);
        add(m, "TTWO", "Communication Services", "electronic-gaming-multimedia", 30 * b);
        add(m, "RBLX", "Communication Services", "electronic-gaming-multimedia", 25 * b);
        add(m, "U", "Communication Services", "electronic-gaming-multimedia", 8 * b);
        add(m, "NTES", "Communication Services", "electronic-gaming-multimedia", 60 * b);
        add(m, "SONY", "Communication Services", "electronic-gaming-multimedia", 100 * b);
        add(m, "MSFT", "Communication Services", "electronic-gaming-multimedia", 3200 * b);

        // Consumer Cyclical: Auto Manufacturers
        add(m, "TSLA", "Consumer Cyclical", "auto-manufacturers", 600 * b);
        add(m, "GM", "Consumer Cyclical", "auto-manufacturers", 60 * b);
        add(m, "F", "Consumer Cyclical", "auto-manufacturers", 50 * b);
        add(m, "TM", "Consumer Cyclical", "auto-manufacturers", 250 * b);
        add(m, "HMC", "Consumer Cyclical", "auto-manufacturers", 50 * b);
        add(m, "STLA", "Consumer Cyclical", "auto-manufacturers", 70 * b);
        add(m, "RIVN", "Consumer Cyclical", "auto-manufacturers", 15 * b);

        // Industrials: Aerospace & Defense
        add(m, "LMT", "Industrials", "aerospace-defense", 110 * b);
        add(m, "NOC", "Industrials", "aerospace-defense", 70 * b);
        add(m, "RTX", "Industrials", "aerospace-defense", 150 * b);
        add(m, "BA", "Industrials", "aerospace-defense", 90 * b);
        add(m, "GD", "Industrials", "aerospace-defense", 70 * b);
        add(m, "LHX", "Industrials", "aerospace-defense", 45 * b);
        add(m, "HII", "Industrials", "aerospace-defense", 10 * b);

        // Real Estate: REIT – Data Centers
        add(m, "EQIX", "Real Estate", "reit-data-centers", 85 * b);
        add(m, "DLR", "Real Estate", "reit-data-centers", 35 * b);
        add(m, "IRM", "Real Estate", "reit-data-centers", 12 * b);
        add(m, "AMT", "Real Estate", "reit-data-centers", 90 * b);
        add(m, "CCI", "Real Estate", "reit-data-centers", 35 * b);
        add(m, "SBAC", "Real Estate", "reit-data-centers", 25 * b);
        add(m, "QTS", "Real Estate", "reit-data-centers", 15 * b);

        // Basic Materials: Copper
        add(m, "FCX", "Basic Materials", "copper", 70 * b);
        add(m, "SCCO", "Basic Materials", "copper", 55 * b);
        add(m, "TECK", "Basic Materials", "copper", 30 * b);
        add(m, "BHP", "Basic Materials", "copper", 150 * b);
        add(m, "RIO", "Basic Materials", "copper", 110 * b);
        add(m, "GLNCY", "Basic Materials", "copper", 60 * b);
        add(m, "AA", "Basic Materials", "copper", 10 * b);

        // Oil & Gas E&P (Energy)
        add(m, "XOM", "Energy", "oil-gas-ep", 450 * b);
        add(m, "CVX", "Energy", "oil-gas-ep", 300 * b);
        add(m, "COP", "Energy", "oil-gas-ep", 150 * b);
        add(m, "EOG", "Energy", "oil-gas-ep", 75 * b);
        add(m, "PXD", "Energy", "oil-gas-ep", 65 * b);
        add(m, "OXY", "Energy", "oil-gas-ep", 55 * b);
        add(m, "DVN", "Energy", "oil-gas-ep", 32 * b);
        add(m, "FANG", "Energy", "oil-gas-ep", 28 * b);
        add(m, "APA", "Energy", "oil-gas-ep", 12 * b);
        add(m, "MRO", "Energy", "oil-gas-ep", 18 * b);
        add(m, "HES", "Energy", "oil-gas-ep", 40 * b);
        add(m, "CNQ", "Energy", "oil-gas-ep", 60 * b);
        add(m, "SU", "Energy", "oil-gas-ep", 55 * b);

        // Oil & Gas Integrated (Energy)
        add(m, "SHEL", "Energy", "oil-gas-integrated", 200 * b);
        add(m, "BP", "Energy", "oil-gas-integrated", 100 * b);
        add(m, "TOT", "Energy", "oil-gas-integrated", 150 * b);

        // Oil & Gas Equipment & Services (Energy)
        add(m, "SLB", "Energy", "oil-gas-equipment-services", 70 * b);
        add(m, "HAL", "Energy", "oil-gas-equipment-services", 35 * b);
        add(m, "BKR", "Energy", "oil-gas-equipment-services", 30 * b);

        // Renewable Utilities (Utilities)
        add(m, "NEE", "Utilities", "renewable-utilities", 150 * b);

        return Map.copyOf(m);
    }

    private static void add(Map<String, ConstituentMeta> m, String ticker, String sector, String industry, double marketCap) {
        // companyName/tradable은 최소 메타로만 유지 (필요 시 확장)
        m.put(ticker, new ConstituentMeta(ticker, ticker, sector, industry, marketCap, true));
    }
}
