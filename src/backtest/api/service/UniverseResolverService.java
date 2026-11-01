package backtest.api.service;

import backtest.api.dto.VirtualEtfDefinitionDto;
import backtest.api.dto.VirtualEtfPreviewDto;
import backtest.api.dto.UniverseDto;
import backtest.builder.Universe;
import backtest.builder.ValuationFilter;
import backtest.builder.ValuationStrategyGroup;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 유니버스 설정 + 기업가치 필터 → 실제 종목 리스트 확정.
 * INDUSTRIES + useVirtualEtf 시 virtual ETF 정의와 구성 종목 반환.
 */
@Service
public class UniverseResolverService {

    /** resolve 결과: resolvedSymbols + optional virtualEtfDefinition */
    public record ResolvedUniverseResult(List<String> resolvedSymbols, VirtualEtfDefinitionDto virtualEtfDefinition) {
        public ResolvedUniverseResult(List<String> resolvedSymbols) {
            this(resolvedSymbols, null);
        }
    }

    private final UniverseCatalogService catalogService;
    private final VirtualEtfService virtualEtfService;

    /** 50개 메트릭 기본값 (프론트 valuationSchema와 동일 키). 미존재 시 필터에서 null 처리 */
    private static Map<String, Double> baseValuation50() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("PER", 20.0);
        m.put("Forward PER", 18.0);
        m.put("PBR", 2.0);
        m.put("PSR", 3.0);
        m.put("PEG", 1.5);
        m.put("PCR", 15.0);
        m.put("EV/EBITDA", 12.0);
        m.put("EV/Sales", 4.0);
        m.put("Dividend Yield", 1.5);
        m.put("ROE", 0.15);
        m.put("ROA", 0.08);
        m.put("ROIC", 0.12);
        m.put("Gross Margin", 0.40);
        m.put("Operating Margin", 0.20);
        m.put("Net Margin", 0.12);
        m.put("EBITDA Margin", 0.25);
        m.put("Current Ratio", 1.5);
        m.put("Quick Ratio", 1.2);
        m.put("Debt/Equity", 0.5);
        m.put("Interest Coverage", 8.0);
        m.put("Revenue Growth YoY", 0.10);
        m.put("Revenue CAGR 3Y", 0.08);
        m.put("EPS Growth YoY", 0.12);
        m.put("EPS CAGR 3Y", 0.10);
        m.put("Net Income Growth YoY", 0.15);
        m.put("Operating Income Growth YoY", 0.11);
        m.put("FCF Growth YoY", 0.08);
        m.put("FCF Yield", 0.04);
        m.put("Market Cap", 500e9);
        m.put("Enterprise Value", 520e9);
        m.put("Beta", 1.0);
        m.put("Price to Free Cash Flow", 20.0);
        m.put("Book Value Growth YoY", 0.05);
        m.put("Asset Growth YoY", 0.06);
        m.put("Liability Growth YoY", 0.04);
        m.put("Shares Outstanding", 1e9);
        m.put("Share Dilution YoY", 0.01);
        m.put("Price 52W High Gap", -0.05);
        m.put("Price 52W Low Gap", 0.20);
        m.put("Insider Ownership", 0.10);
        m.put("Institutional Ownership", 0.65);
        m.put("Short Interest", 0.02);
        m.put("Short Float", 0.025);
        m.put("Payout Ratio", 0.30);
        m.put("Altman Z Score", 2.5);
        m.put("Piotroski F Score", 6.0);
        m.put("Return on Invested Capital Growth", 0.08);
        m.put("Gross Profit Growth YoY", 0.09);
        m.put("Operating Cash Flow Growth YoY", 0.07);
        m.put("Net Debt / EBITDA", 1.2);
        return m;
    }

    private static Map<String, Double> mergeValuation(Object... overrides) {
        Map<String, Double> m = new LinkedHashMap<>(baseValuation50());
        for (int i = 0; i < overrides.length; i += 2) {
            m.put((String) overrides[i], ((Number) overrides[i + 1]).doubleValue());
        }
        return m;
    }

    /** 샘플: 티커별 섹터/기업가치 50개 메트릭 (실제 데이터는 외부 API로 대체) */
    private static final Map<String, SymbolMeta> SAMPLE_CATALOG = Map.ofEntries(
            entry("AAPL", "Technology", mergeValuation("PER", 28.0, "ROE", 0.45, "Market Cap", 3e12, "Enterprise Value", 3.05e12)),
            entry("MSFT", "Technology", mergeValuation("PER", 35.0, "ROE", 0.40, "Market Cap", 2.8e12, "Enterprise Value", 2.85e12)),
            entry("GOOGL", "Technology", mergeValuation("PER", 25.0, "ROE", 0.25, "Market Cap", 1.8e12, "Enterprise Value", 1.82e12)),
            entry("AMZN", "Consumer Cyclical", mergeValuation("PER", 75.0, "ROE", 0.15, "Market Cap", 1.9e12, "Enterprise Value", 1.95e12)),
            entry("META", "Communication Services", mergeValuation("PER", 22.0, "ROE", 0.30, "Market Cap", 1.2e12, "Enterprise Value", 1.22e12)),
            entry("NVDA", "Semiconductor", mergeValuation("PER", 65.0, "ROE", 0.90, "Market Cap", 2.2e12, "Enterprise Value", 2.18e12)),
            entry("JPM", "Financial Services", mergeValuation("PER", 11.0, "ROE", 0.14, "Market Cap", 500e9, "Enterprise Value", 520e9)),
            entry("JNJ", "Healthcare", mergeValuation("PER", 15.0, "ROE", 0.20, "Market Cap", 400e9, "Enterprise Value", 410e9)),
            entry("SPY", "ETF", mergeValuation("PER", 20.0, "ROE", 0.0, "Market Cap", 400e9, "Enterprise Value", 398e9)),
            entry("QQQ", "ETF", mergeValuation("PER", 22.0, "ROE", 0.0, "Market Cap", 200e9, "Enterprise Value", 199e9))
    );

    public UniverseResolverService(UniverseCatalogService catalogService,
                                   VirtualEtfService virtualEtfService) {
        this.catalogService = catalogService;
        this.virtualEtfService = virtualEtfService;
    }

    /**
     * Preview API/실행 공통: universe(legacy 포함) -> 정규화 -> Virtual ETF preview 생성.
     * preview와 actual이 동일한 정규화/구성 규칙을 사용하도록 공통 entrypoint를 제공한다.
     */
    public VirtualEtfPreviewDto previewVirtualEtfFromUniverse(Universe universe) {
        // 하위호환: preview API는 asOfDate가 없으므로 기존처럼 "현재 시점" 기준으로 계산
        return resolveVirtualEtf(universe, null);
    }

    /**
     * Preview API 공통: sectorIndustrySelections -> universe 구성 -> 정규화 -> Virtual ETF preview 생성.
     * (capGroup 누락/legacy 문자열 등은 normalizeUniverseForExecution에서 보정)
     */
    public VirtualEtfPreviewDto previewVirtualEtfFromSelections(List<UniverseDto.SectorIndustrySelectionDto> selections) {
        if (selections == null || selections.isEmpty()) {
            throw new IllegalArgumentException("sectorIndustrySelections 는 1개 이상이어야 합니다.");
        }
        List<Universe.SectorIndustrySelection> domainSelections = selections.stream()
                .filter(Objects::nonNull)
                .map(s -> new Universe.SectorIndustrySelection(s.sector(), s.industries(), s.capGroup()))
                .toList();
        Universe u = new Universe(
                "INDUSTRIES",
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null,
                true,
                null,
                domainSelections
        );
        // 하위호환: preview API는 asOfDate가 없으므로 기존처럼 "현재 시점" 기준으로 계산
        return resolveVirtualEtf(u, null);
    }

    /**
     * 하위호환용 sector/industry → sectorIndustrySelections 변환 유틸.
     * <p>
     * 우선순위:
     * 1) universe.sectorIndustrySelections 가 이미 존재하면 그대로 사용
     * 2) selectedSector(+ selectedIndustry / marketCapGroup) 세트가 있으면 단일 블록으로 변환
     * 3) sectors[] 만 있으면 각 sector 에 industries=['ANY'], capGroup=null 블록 생성
     * <p>
     * Phase1 에서는 Resolver 핵심 로직에서 아직 이 메서드를 사용하지 않고,
     * 이후 Phase 에서 다중 섹터/industry 지원을 위해 활용한다.
     */
    public static List<Universe.SectorIndustrySelection> toSectorIndustrySelections(Universe universe) {
        if (universe == null) {
            return List.of();
        }

        List<Universe.SectorIndustrySelection> existing = universe.sectorIndustrySelections();
        if (existing != null && !existing.isEmpty()) {
            return existing;
        }

        List<Universe.SectorIndustrySelection> result = new ArrayList<>();

        // 2) legacy: selectedSector (+ selectedIndustry / marketCapGroup)
        if (universe.selectedSector() != null && !universe.selectedSector().isBlank()) {
            String sector = universe.selectedSector();
            String marketCapGroup = universe.marketCapGroup();

            // legacy: industries[]가 있으면 multi-industry로 사용 (selectedIndustry보다 우선)
            List<String> legacyIndustries = universe.industries();
            List<String> industries;
            if (legacyIndustries != null && !legacyIndustries.isEmpty()) {
                industries = legacyIndustries.stream()
                        .filter(Objects::nonNull)
                        .map(String::trim)
                        .filter(s -> !s.isBlank())
                        .distinct()
                        .toList();
            } else {
                String selectedIndustry = universe.selectedIndustry();
                String effectiveIndustry = (selectedIndustry != null && !selectedIndustry.isBlank())
                        ? selectedIndustry
                        : "ANY";
                industries = List.of(effectiveIndustry);
            }
            if (industries.isEmpty()) {
                industries = List.of("ANY");
            }

            // capGroup 은 industries 가 ['ANY'] 일 때만 의미 있음
            boolean anyOnly = industries.size() == 1 && "ANY".equalsIgnoreCase(industries.get(0));
            String effectiveCapGroup =
                    (anyOnly && marketCapGroup != null && !marketCapGroup.isBlank())
                            ? marketCapGroup
                            : null;

            result.add(new Universe.SectorIndustrySelection(sector, industries, effectiveCapGroup));
            return List.copyOf(result);
        }

        // 3) legacy: sectors[] 만 있는 경우 → 각 sector 에 ANY 블록 생성
        List<String> sectors = universe.sectors();
        if (sectors != null && !sectors.isEmpty()) {
            for (String sector : sectors) {
                if (sector == null || sector.isBlank()) continue;
                result.add(new Universe.SectorIndustrySelection(sector, List.of("ANY"), null));
            }
        }

        return List.copyOf(result);
    }

    /**
     * 유니버스 + 기업가치 전략 그룹 + 기간 → resolved symbols (+ optional virtual ETF 정의).
     */
    public ResolvedUniverseResult resolveWithStrategyGroups(Universe universe, List<ValuationStrategyGroup> valuationStrategyGroups,
                                                            LocalDate start, LocalDate end) {
        // SECTORS/SECTOR 모드는 단일 백테스트에서 synthetic Virtual ETF로 실행 가능해야 한다.
        if (("SECTORS".equalsIgnoreCase(universe.mode()) || "SECTOR".equalsIgnoreCase(universe.mode()))
                && universe.sectors() != null && !universe.sectors().isEmpty()) {
            List<backtest.api.dto.UniverseDto.SectorIndustrySelectionDto> sels = universe.sectors().stream()
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .distinct()
                    .map(sec -> new backtest.api.dto.UniverseDto.SectorIndustrySelectionDto(
                            sec,
                            List.of("ANY"),
                            universe.marketCapGroup() != null && !universe.marketCapGroup().isBlank()
                                    ? universe.marketCapGroup()
                                    : "TOP"
                    ))
                    .toList();
            // (변경) Virtual ETF 구성은 백테스트 startDate(as-of) 기준으로 필터링(서바이버십 바이어스 완화)
            VirtualEtfPreviewDto preview = virtualEtfService.preview(sels, start);
            return new ResolvedUniverseResult(preview.constituents(), virtualEtfService.toDefinition(preview, start));
        }
        if ("INDUSTRIES".equals(universe.mode()) && isVirtualEtfRequested(universe)) {
            // (변경) Virtual ETF 구성은 백테스트 startDate(as-of) 기준으로 필터링(서바이버십 바이어스 완화)
            VirtualEtfPreviewDto preview = resolveVirtualEtf(universe, start);
            return new ResolvedUniverseResult(preview.constituents(), virtualEtfService.toDefinition(preview, start));
        }
        List<String> candidates = resolveUniverseOnly(universe);
        if (valuationStrategyGroups == null || valuationStrategyGroups.isEmpty()) {
            return withSymbolMultiVirtualEtf(universe, candidates);
        }
        List<ValuationStrategyGroup> enabledGroups = valuationStrategyGroups.stream()
                .filter(g -> g.enabled())
                .toList();
        if (enabledGroups.isEmpty()) return withSymbolMultiVirtualEtf(universe, candidates);

        Set<String> passed = new LinkedHashSet<>();
        for (ValuationStrategyGroup group : enabledGroups) {
            List<ValuationFilter> conditions = group.conditions().stream()
                    .filter(f -> f.enabled() != null && f.enabled())
                    .toList();
            if (conditions.isEmpty()) continue;
            List<String> groupPassed = applyValuationFilters(candidates, conditions, true);
            passed.addAll(groupPassed);
        }
        return withSymbolMultiVirtualEtf(universe, new ArrayList<>(passed));
    }

    /**
     * 유니버스 + 기업가치 필터 + 기간 → resolved symbols (+ optional virtual ETF 정의).
     */
    public ResolvedUniverseResult resolve(Universe universe, List<ValuationFilter> valuationFilters,
                                          String valuationCombine, LocalDate start, LocalDate end) {
        // SECTORS/SECTOR 모드는 단일 백테스트에서 synthetic Virtual ETF로 실행 가능해야 한다.
        if (("SECTORS".equalsIgnoreCase(universe.mode()) || "SECTOR".equalsIgnoreCase(universe.mode()))
                && universe.sectors() != null && !universe.sectors().isEmpty()) {
            List<backtest.api.dto.UniverseDto.SectorIndustrySelectionDto> sels = universe.sectors().stream()
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .distinct()
                    .map(sec -> new backtest.api.dto.UniverseDto.SectorIndustrySelectionDto(
                            sec,
                            List.of("ANY"),
                            universe.marketCapGroup() != null && !universe.marketCapGroup().isBlank()
                                    ? universe.marketCapGroup()
                                    : "TOP"
                    ))
                    .toList();
            // (변경) Virtual ETF 구성은 백테스트 startDate(as-of) 기준으로 필터링(서바이버십 바이어스 완화)
            VirtualEtfPreviewDto preview = virtualEtfService.preview(sels, start);
            return new ResolvedUniverseResult(preview.constituents(), virtualEtfService.toDefinition(preview, start));
        }
        if ("INDUSTRIES".equals(universe.mode()) && isVirtualEtfRequested(universe)) {
            // (변경) Virtual ETF 구성은 백테스트 startDate(as-of) 기준으로 필터링(서바이버십 바이어스 완화)
            VirtualEtfPreviewDto preview = resolveVirtualEtf(universe, start);
            return new ResolvedUniverseResult(preview.constituents(), virtualEtfService.toDefinition(preview, start));
        }
        List<String> candidates = resolveUniverseOnly(universe);
        if (valuationFilters == null || valuationFilters.isEmpty()) {
            return withSymbolMultiVirtualEtf(universe, candidates);
        }
        List<ValuationFilter> enabled = valuationFilters.stream()
                .filter(f -> f.enabled() != null && f.enabled())
                .toList();
        if (enabled.isEmpty()) return withSymbolMultiVirtualEtf(universe, candidates);
        List<String> out = applyValuationFilters(candidates, enabled, "AND".equalsIgnoreCase(valuationCombine));
        return withSymbolMultiVirtualEtf(universe, out);
    }

    private ResolvedUniverseResult withSymbolMultiVirtualEtf(Universe universe, List<String> resolvedSymbols) {
        List<String> out = resolvedSymbols != null ? resolvedSymbols : List.of();
        if (isSymbolMultiRequested(universe) && out.size() >= 2) {
            // 하위호환: SYMBOL_MULTI는 기간 정보가 없으므로 "현재 시점" 기준 필터(또는 미적용)
            VirtualEtfPreviewDto preview = virtualEtfService.previewSymbols(out, null);
            return new ResolvedUniverseResult(out, virtualEtfService.toDefinition(preview, null));
        }
        return new ResolvedUniverseResult(out);
    }

    private static boolean isSymbolMultiRequested(Universe universe) {
        if (universe == null) return false;
        if (!"SYMBOLS".equalsIgnoreCase(universe.mode())) return false;
        return universe.symbols() != null && universe.symbols().stream().filter(s -> s != null && !s.isBlank()).count() >= 2;
    }

    private List<String> resolveUniverseOnly(Universe universe) {
        String mode = universe.mode() != null ? universe.mode().toUpperCase() : "ALL";
        switch (mode) {
            case "SYMBOLS":
                return universe.symbols() != null ? new ArrayList<>(universe.symbols()) : List.of();
            case "SECTOR":
            case "SECTORS":
                return resolveBySectors(universe.sectors());
            case "INDUSTRIES":
                return List.of();
            default:
                return new ArrayList<>(SAMPLE_CATALOG.keySet());
        }
    }

    private List<String> resolveBySectors(List<String> sectors) {
        if (sectors == null || sectors.isEmpty()) return List.of();
        Set<String> out = new LinkedHashSet<>();
        for (String ticker : SAMPLE_CATALOG.keySet()) {
            SymbolMeta m = SAMPLE_CATALOG.get(ticker);
            if (m != null && sectors.stream().anyMatch(s -> s.equalsIgnoreCase(m.sector))) {
                out.add(ticker);
            }
        }
        return new ArrayList<>(out);
    }

    private List<String> applyValuationFilters(List<String> candidates, List<ValuationFilter> filters, boolean andMode) {
        if (candidates.isEmpty()) return List.of();
        Set<String> withWeight = new LinkedHashSet<>(candidates);
        List<String> ordered = new ArrayList<>(candidates);

        boolean hasWeight = filters.stream().anyMatch(f -> f.weight() != null && f.weight() != 0);
        if (hasWeight) {
            Map<String, Double> score = new HashMap<>();
            for (String t : candidates) score.put(t, 0.0);
            for (ValuationFilter f : filters) {
                if (f.weight() == null || f.weight() == 0) continue;
                double w = f.weight();
                List<Scored> sorted = scoreByMetric(candidates, f);
                for (int i = 0; i < sorted.size(); i++) {
                    String ticker = sorted.get(i).ticker;
                    score.merge(ticker, w * (sorted.size() - i), Double::sum);
                }
            }
            ordered = score.entrySet().stream()
                    .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                    .map(Map.Entry::getKey)
                    .toList();
        } else {
            for (ValuationFilter f : filters) {
                List<String> pass = filterOne(candidates, f);
                if (andMode) {
                    candidates = candidates.stream().filter(pass::contains).toList();
                } else {
                    Set<String> set = new LinkedHashSet<>(candidates);
                    set.addAll(pass);
                    candidates = new ArrayList<>(set);
                }
            }
            ordered = candidates;
        }
        return ordered;
    }

    private List<String> filterOne(List<String> candidates, ValuationFilter f) {
        String op = f.operator() != null ? f.operator() : ">=";
        List<Scored> scored = scoreByMetric(candidates, f);
        switch (op.toUpperCase()) {
            case "TOPN":
                int n = f.rankN() != null ? Math.max(1, f.rankN()) : 10;
                return scored.stream().limit(n).map(s -> s.ticker).toList();
            case "BOTTOMN":
                int m = f.rankN() != null ? Math.max(1, f.rankN()) : 10;
                return scored.stream().skip(Math.max(0, scored.size() - m)).map(s -> s.ticker).toList();
            case "BETWEEN":
                double min = f.minValue() != null ? f.minValue() : Double.NEGATIVE_INFINITY;
                double max = f.maxValue() != null ? f.maxValue() : Double.POSITIVE_INFINITY;
                return scored.stream().filter(s -> s.value != null && s.value >= min && s.value <= max)
                        .map(s -> s.ticker).toList();
            case ">":
            case ">=":
            case "<":
            case "<=":
                double v = f.value() != null ? f.value() : 0;
                return scored.stream().filter(s -> {
                    if (s.value == null) return "include".equalsIgnoreCase(f.nullHandling());
                    return compare(s.value, op, v);
                }).map(s -> s.ticker).toList();
            default:
                return candidates;
        }
    }

    private boolean compare(double actual, String op, double v) {
        return switch (op.toUpperCase()) {
            case ">" -> actual > v;
            case ">=" -> actual >= v;
            case "<" -> actual < v;
            case "<=" -> actual <= v;
            default -> false;
        };
    }

    private List<Scored> scoreByMetric(List<String> candidates, ValuationFilter f) {
        String metric = f.metric() != null ? f.metric() : "";
        boolean asc = "asc".equalsIgnoreCase(f.sortDirection());
        List<Scored> list = new ArrayList<>();
        for (String t : candidates) {
            Double val = getMetric(t, metric);
            list.add(new Scored(t, val));
        }
        list.sort((a, b) -> {
            if (a.value == null && b.value == null) return 0;
            if (a.value == null) return "worst".equalsIgnoreCase(f.nullHandling()) ? 1 : -1;
            if (b.value == null) return "worst".equalsIgnoreCase(f.nullHandling()) ? -1 : 1;
            return asc ? Double.compare(a.value, b.value) : Double.compare(b.value, a.value);
        });
        return list;
    }

    private Double getMetric(String ticker, String metricKey) {
        SymbolMeta m = SAMPLE_CATALOG.get(ticker);
        if (m == null || m.valuation == null) return null;
        Object v = m.valuation.get(metricKey);
        if (v instanceof Number n) return n.doubleValue();
        return null;
    }

    private static Map.Entry<String, SymbolMeta> entry(String ticker, String sector, Map<String, Double> valuation) {
        return Map.entry(ticker, new SymbolMeta(ticker, sector, valuation));
    }

    private static Map<String, Double> map(Object... kv) {
        Map<String, Double> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], ((Number) kv[i + 1]).doubleValue());
        }
        return m;
    }

    private VirtualEtfPreviewDto resolveVirtualEtf(Universe universe, LocalDate asOfDate) {
        NormalizedSelections normalized = normalizeUniverseForExecution(universe);
        List<Universe.SectorIndustrySelection> selections = normalized.selections();
        if (selections.isEmpty()) {
            // 여기까지 왔다는 것은 INDUSTRIES + Virtual ETF 실행을 요청했는데 selection 기반 복구가 불가능한 케이스.
            // 단, 기존 저장 전략이 virtualEtf 스펙(constituents)을 보유하고 있는 경우에는 해당 스펙으로 실행을 허용한다.
            Universe.VirtualEtfSpec legacy = universe.virtualEtf();
            if (legacy != null && legacy.enabled() && legacy.constituents() != null && !legacy.constituents().isEmpty()) {
                List<String> constituents = legacy.constituents().stream()
                        .filter(Objects::nonNull)
                        .map(String::trim)
                        .filter(s -> !s.isBlank())
                        .distinct()
                        .toList();
                if (!constituents.isEmpty()) {
                    List<String> warnings = new ArrayList<>();
                    warnings.add("저장된 전략의 selection 정보가 누락되어, 저장된 virtualEtf.constituents 스펙으로 실행합니다. (legacy fallback)");
                    warnings.addAll(normalized.warnings());
                    VirtualEtfPreviewDto.SelectionBreakdown breakdown = new VirtualEtfPreviewDto.SelectionBreakdown(
                            "LEGACY_SPEC",
                            List.of(),
                            null,
                            constituents.size(),
                            "LEGACY_SPEC",
                            warnings
                    );
                    String name = legacy.displayName() != null && !legacy.displayName().isBlank()
                            ? legacy.displayName()
                            : "Virtual ETF (LEGACY_SPEC, " + constituents.size() + " holdings)";
                    return new VirtualEtfPreviewDto(
                            null,
                            null,
                            null,
                            "LEGACY_SPEC",
                            constituents.size(),
                            constituents,
                            name,
                            legacy.basePrice(),
                            legacy.weighting(),
                            "LEGACY virtualEtf.constituents",
                            List.of(breakdown)
                    );
                }
            }

            throw new IllegalArgumentException("INDUSTRIES 모드에서 Virtual ETF 를 구성할 수 없습니다. 섹터/산업 선택을 확인하세요. (selection 복구 실패)");
        }
        // 도메인 Universe.SectorIndustrySelection -> API UniverseDto.SectorIndustrySelectionDto 로 매핑
        List<backtest.api.dto.UniverseDto.SectorIndustrySelectionDto> dtoSelections = selections.stream()
                .map(sel -> new backtest.api.dto.UniverseDto.SectorIndustrySelectionDto(
                        sel.sector(),
                        sel.industries(),
                        sel.capGroup()
                ))
                .toList();
        // (변경) startDate(asOfDate) 기준 구성 종목 필터링(서바이버십 바이어스 완화)
        return virtualEtfService.preview(dtoSelections, asOfDate);
    }

    private static boolean isVirtualEtfRequested(Universe universe) {
        if (universe == null) return false;
        if (!"INDUSTRIES".equalsIgnoreCase(universe.mode())) return false;
        // 기존 isVirtualEtfEnabled()는 virtualEtf 스펙까지 요구하므로, 실행 요청 판정에는 사용하지 않는다.
        if (Boolean.TRUE.equals(universe.useVirtualEtf())) return true;
        if (universe.sectorIndustrySelections() != null && !universe.sectorIndustrySelections().isEmpty()) return true;
        if (universe.selectedSector() != null && !universe.selectedSector().isBlank()) return true;
        if (universe.selectedIndustry() != null && !universe.selectedIndustry().isBlank()) return true;
        if (universe.industries() != null && !universe.industries().isEmpty()) return true;
        if (universe.sectors() != null && !universe.sectors().isEmpty()) return true;
        return false;
    }

    private record NormalizedSelections(List<Universe.SectorIndustrySelection> selections, boolean usedLegacyFallback, List<String> warnings) {
        private NormalizedSelections {
            selections = selections != null ? List.copyOf(selections) : List.of();
            warnings = warnings != null ? List.copyOf(warnings) : List.of();
        }
    }

    /**
     * 백테스트 실행 직전 universe 정규화:
     * - sectorIndustrySelections가 없으면 legacy(selectedSector/selectedIndustry/sectors/industries)로부터 복구
     * - ANY 블록에서 capGroup이 없으면 기본 TOP 부여
     * - selectedIndustry만 있는 경우 sector를 역추론 시도
     * - 지원되지 않는 legacy sector는 스킵(크래시 방지)
     */
    private static NormalizedSelections normalizeUniverseForExecution(Universe universe) {
        List<String> warnings = new ArrayList<>();
        boolean usedLegacy = false;

        if (universe == null) return new NormalizedSelections(List.of(), true, List.of("universe가 null입니다."));

        List<Universe.SectorIndustrySelection> base = universe.sectorIndustrySelections();
        if (base == null || base.isEmpty()) {
            usedLegacy = true;

            // 규칙 5: selectedIndustry만 있고 selectedSector가 없으면 sector 역추론
            if ((universe.selectedSector() == null || universe.selectedSector().isBlank())
                    && universe.selectedIndustry() != null && !universe.selectedIndustry().isBlank()) {
                String inferred = FallbackSectorIndustryCatalog.inferSectorByIndustry(universe.selectedIndustry());
                if (inferred != null) {
                    warnings.add("selectedIndustry만 있어 sector를 '" + inferred + "'로 역추론했습니다.");
                    String indValue = FallbackSectorIndustryCatalog.resolveIndustryValue(inferred, universe.selectedIndustry());
                    if (indValue == null) {
                        warnings.add("industry 값을 정규화하지 못해 raw 값을 사용합니다: " + universe.selectedIndustry());
                        indValue = universe.selectedIndustry();
                    }
                    base = List.of(new Universe.SectorIndustrySelection(inferred, List.of(indValue), null));
                } else {
                    warnings.add("selectedIndustry만 있고 sector 역추론에 실패했습니다: " + universe.selectedIndustry());
                    return new NormalizedSelections(List.of(), true, warnings);
                }
            } else {
                base = toSectorIndustrySelections(universe);
            }
        }

        // 지원되지 않는 legacy sector는 스킵 (500 방지)
        // 단, 저장된 값에 공백/대소문자 차이가 있어도 복구할 수 있도록 trim + canonicalize 한다.
        List<Universe.SectorIndustrySelection> filtered = new ArrayList<>();
        for (Universe.SectorIndustrySelection s : base) {
            if (s == null || s.sector() == null || s.sector().isBlank()) continue;
            String raw = s.sector();
            String trimmed = raw.trim();
            if (trimmed.isBlank()) continue;
            String canonical = FallbackSectorIndustryCatalog.SECTORS.stream()
                    .filter(sec -> sec.equalsIgnoreCase(trimmed))
                    .findFirst()
                    .orElse(trimmed);
            if (!canonical.equals(raw)) {
                usedLegacy = true;
                warnings.add("sector 값을 정규화했습니다: '" + raw + "' -> '" + canonical + "'");
            }
            Universe.SectorIndustrySelection canonSel = new Universe.SectorIndustrySelection(canonical, s.industries(), s.capGroup());
            boolean ok = FallbackSectorIndustryCatalog.isValidSector(canonSel.sector());
            if (!ok) {
                warnings.add("지원되지 않는 legacy sector를 무시합니다: " + canonSel.sector());
                continue;
            }
            filtered.add(canonSel);
        }

        List<Universe.SectorIndustrySelection> normalized = new ArrayList<>();
        for (Universe.SectorIndustrySelection s : filtered) {
            String sector = s.sector() != null ? s.sector().trim() : s.sector();
            List<String> industries = s.industries() != null ? s.industries() : List.of();
            if (industries.isEmpty()) {
                warnings.add("sector=" + sector + " industries가 비어 있어 ANY로 대체합니다.");
                industries = List.of("ANY");
            }

            boolean hasAny = industries.stream().anyMatch(i -> "ANY".equalsIgnoreCase(i));
            boolean hasSpecific = industries.stream().anyMatch(i -> !"ANY".equalsIgnoreCase(i));
            if (hasAny && hasSpecific) {
                usedLegacy = true;
                warnings.add("sector=" + sector + " 에서 ANY+specific 혼용이 감지되어 ANY로 정리합니다.");
                industries = List.of("ANY");
                hasAny = true;
                hasSpecific = false;
            }

            String capGroup = s.capGroup();
            if (hasAny) {
                // sector only(ANY) 전략이 capGroup 없이도 동작하도록 기본값 TOP 부여
                if (capGroup == null || capGroup.isBlank()) {
                    usedLegacy = true;
                    capGroup = universe.marketCapGroup() != null && !universe.marketCapGroup().isBlank()
                            ? universe.marketCapGroup()
                            : "TOP";
                    warnings.add("sector=" + sector + " ANY 블록에 capGroup이 없어 '" + capGroup + "' 기본값을 적용했습니다.");
                }
                normalized.add(new Universe.SectorIndustrySelection(sector, List.of("ANY"), capGroup));
            } else {
                // specific industry는 value/label 정규화
                List<String> normInd = industries.stream()
                        .map(ind -> {
                            String rawInd = ind != null ? ind.trim() : ind;
                            String v = FallbackSectorIndustryCatalog.resolveIndustryValue(sector, rawInd);
                            if (v != null) return v;
                            // 매칭 실패 시 raw 유지 (Phase2에서 최소 종목 제한 제거 후에도 0이면 그때만 실패)
                            warnings.add("sector=" + sector + " industry 정규화 실패(원본 유지): " + rawInd);
                            return rawInd;
                        })
                        .filter(Objects::nonNull)
                        .filter(x -> !x.isBlank())
                        .distinct()
                        .toList();
                if (normInd.isEmpty()) {
                    usedLegacy = true;
                    warnings.add("sector=" + sector + " 의 industry 목록이 비어 ANY로 대체합니다.");
                    String effCap = universe.marketCapGroup() != null && !universe.marketCapGroup().isBlank()
                            ? universe.marketCapGroup()
                            : "TOP";
                    normalized.add(new Universe.SectorIndustrySelection(sector, List.of("ANY"), effCap));
                } else {
                    normalized.add(new Universe.SectorIndustrySelection(sector, normInd, null));
                }
            }
        }

        return new NormalizedSelections(List.copyOf(normalized), usedLegacy, warnings);
    }

    private record SymbolMeta(String ticker, String sector, Map<String, Double> valuation) {}
    private record Scored(String ticker, Double value) {}
}
