package backtest.api.controller;

import backtest.api.dto.*;
import backtest.api.service.IndustryCatalogService;
import backtest.api.service.FallbackSectorIndustryCatalog;
import backtest.api.service.UniverseCatalogService;
import backtest.api.service.UniverseResolverService;
import backtest.api.service.VirtualEtfService;
import backtest.builder.Universe;
import backtest.builder.ValuationFilter;
import backtest.builder.ValuationStrategyGroup;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 유니버스/섹터/산업/리졸브 API.
 */
@RestController
@RequestMapping("/api/universe")
public class UniverseController {

    private final UniverseCatalogService catalogService;
    private final UniverseResolverService resolverService;
    private final IndustryCatalogService industryCatalogService;
    private final VirtualEtfService virtualEtfService;

    public UniverseController(UniverseCatalogService catalogService,
                              UniverseResolverService resolverService,
                              IndustryCatalogService industryCatalogService,
                              VirtualEtfService virtualEtfService) {
        this.catalogService = catalogService;
        this.resolverService = resolverService;
        this.industryCatalogService = industryCatalogService;
        this.virtualEtfService = virtualEtfService;
    }

    @GetMapping("/sectors")
    public ResponseEntity<List<String>> getSectors() {
        return ResponseEntity.ok(catalogService.getSectors());
    }

    @GetMapping("/industries")
    public ResponseEntity<List<IndustryDto>> getIndustries(@RequestParam(required = false) String sector) {
        return ResponseEntity.ok(industryCatalogService.getIndustries(sector));
    }

    /**
     * 고정 catalog 기준으로 industry별 티커 수(>=7) 충족 여부를 점검하는 진단용 API.
     * <p>
     * - 외부 스크래핑에 의존하지 않고 fallback 로컬 데이터만으로도 preview/backtest가 안정적으로 동작하는지 확인한다.
     * - 운영 노출이 부담되면 추후 내부/개발환경에서만 노출하도록 제한할 수 있다.
     */
    @GetMapping("/catalog/health")
    public ResponseEntity<CatalogHealthResponse> catalogHealth() {
        List<SectorHealth> sectors = new ArrayList<>();
        List<String> globalWarnings = new ArrayList<>();

        for (String sector : FallbackSectorIndustryCatalog.SECTORS) {
            List<IndustryDto> inds = industryCatalogService.getIndustries(sector);
            List<IndustryHealth> industryHealth = new ArrayList<>();
            int ok = 0;
            for (IndustryDto ind : inds) {
                // 요청 규칙: sector 없이 전체를 합치지 않으며, value는 안정적인 key
                String value = ind.value();
                List<String> tickers = industryCatalogService.getConstituents(value, "TOP");
                int count = tickers != null ? tickers.size() : 0;
                boolean pass = count >= 7;
                if (pass) ok++;
                List<String> warnings = new ArrayList<>();
                if (!pass) {
                    warnings.add("constituents<7 (현재: " + count + ")");
                }
                industryHealth.add(new IndustryHealth(
                        value,
                        ind.label(),
                        count,
                        pass,
                        warnings
                ));
            }
            boolean sectorPass = ok == inds.size();
            if (!sectorPass) {
                globalWarnings.add("sector=" + sector + " 에 7개 미만 industry가 존재합니다.");
            }
            sectors.add(new SectorHealth(sector, inds.size(), ok, sectorPass, industryHealth));
        }

        boolean allPass = globalWarnings.isEmpty();
        return ResponseEntity.ok(new CatalogHealthResponse(allPass, globalWarnings, sectors));
    }

    @GetMapping("/virtual-etf/preview")
    public ResponseEntity<VirtualEtfPreviewDto> getVirtualEtfPreview(
            @RequestParam String sector,
            @RequestParam String industry,
            @RequestParam String marketCapGroup) {
        // legacy GET API도 POST preview와 동일 규칙을 사용하도록 공통화
        UniverseDto.SectorIndustrySelectionDto sel = "ANY".equalsIgnoreCase(industry)
                ? new UniverseDto.SectorIndustrySelectionDto(sector, List.of("ANY"), marketCapGroup)
                : new UniverseDto.SectorIndustrySelectionDto(sector, List.of(industry), null);
        return ResponseEntity.ok(resolverService.previewVirtualEtfFromSelections(List.of(sel)));
    }

    /**
     * POST /api/universe/virtual-etf/preview
     * sectorIndustrySelections 기반 Virtual ETF 미리보기.
     */
    @PostMapping("/virtual-etf/preview")
    public ResponseEntity<VirtualEtfPreviewDto> postVirtualEtfPreview(
            @RequestBody VirtualEtfPreviewRequest request
    ) {
        if (request == null || request.sectorIndustrySelections() == null || request.sectorIndustrySelections().isEmpty()) {
            throw new IllegalArgumentException("sectorIndustrySelections 는 1개 이상이어야 합니다.");
        }
        return ResponseEntity.ok(resolverService.previewVirtualEtfFromSelections(request.sectorIndustrySelections()));
    }

    /**
     * POST /api/universe/resolve - 디버그/검증용. universe + valuationFilters → symbols (+ optional virtualEtfDefinition).
     */
    @PostMapping("/resolve")
    public ResponseEntity<UniverseResolveResponse> resolve(@RequestBody UniverseResolveRequest request) {
        Universe universe = toUniverse(request.universe());
        LocalDate start = request.startDate() != null ? LocalDate.parse(request.startDate()) : LocalDate.now().minusYears(1);
        LocalDate end = request.endDate() != null ? LocalDate.parse(request.endDate()) : LocalDate.now();

        UniverseResolverService.ResolvedUniverseResult resolved;
        if (request.valuationStrategyGroups() != null && !request.valuationStrategyGroups().isEmpty()) {
            List<ValuationStrategyGroup> groups = request.valuationStrategyGroups().stream()
                    .map(d -> new ValuationStrategyGroup(
                            d.id(),
                            d.name(),
                            d.enabled(),
                            toFilters(d.conditions())))
                    .toList();
            resolved = resolverService.resolveWithStrategyGroups(universe, groups, start, end);
        } else {
            List<ValuationFilter> filters = new ArrayList<>();
            if (request.valuationFilters() != null) {
                for (ValuationFilterDto f : request.valuationFilters()) {
                    filters.add(new ValuationFilter(
                            f.id(), f.metric(), f.operator(),
                            f.value(), f.minValue(), f.maxValue(), f.rankN(), f.weight(),
                            f.sortDirection(), f.nullHandling(), f.enabled()));
                }
            }
            String combine = request.valuationCombine() != null ? request.valuationCombine() : "AND";
            resolved = resolverService.resolve(universe, filters, combine, start, end);
        }
        return ResponseEntity.ok(new UniverseResolveResponse(
                resolved.resolvedSymbols(),
                resolved.virtualEtfDefinition()));
    }

    private static Universe toUniverse(UniverseDto dto) {
        if (dto == null) return Universe.all();
        Universe.VirtualEtfSpec spec = null;
        if (dto.virtualEtf() != null && dto.virtualEtf().enabled()) {
            spec = new Universe.VirtualEtfSpec(
                    true,
                    dto.virtualEtf().basePrice(),
                    dto.virtualEtf().weighting() != null ? dto.virtualEtf().weighting() : "EQUAL",
                    dto.virtualEtf().constituentCount(),
                    dto.virtualEtf().constituents(),
                    dto.virtualEtf().displayName()
            );
        }
        List<Universe.SectorIndustrySelection> selections = dto.sectorIndustrySelections() != null
                ? dto.sectorIndustrySelections().stream()
                .map(s -> new Universe.SectorIndustrySelection(s.sector(), s.industries(), s.capGroup()))
                .toList()
                : List.of();
        return new Universe(
                dto.mode(),
                dto.symbols(),
                dto.sectors(),
                dto.industries(),
                dto.selectedSector(),
                dto.selectedIndustry(),
                dto.marketCapGroup(),
                dto.useVirtualEtf(),
                spec,
                selections
        );
    }

    private List<ValuationFilter> toFilters(List<ValuationFilterDto> list) {
        if (list == null) return List.of();
        List<ValuationFilter> result = new ArrayList<>();
        for (ValuationFilterDto f : list) {
            result.add(new ValuationFilter(
                    f.id(), f.metric(), f.operator(),
                    f.value(), f.minValue(), f.maxValue(), f.rankN(), f.weight(),
                    f.sortDirection(), f.nullHandling(), f.enabled()));
        }
        return result;
    }

    public record UniverseResolveRequest(
            UniverseDto universe,
            List<ValuationFilterDto> valuationFilters,
            String valuationCombine,
            List<ValuationStrategyGroupDto> valuationStrategyGroups,
            String startDate,
            String endDate
    ) {}

    public record UniverseResolveResponse(
            List<String> resolvedSymbols,
            VirtualEtfDefinitionDto virtualEtfDefinition
    ) {
        public UniverseResolveResponse(List<String> resolvedSymbols) {
            this(resolvedSymbols, null);
        }
    }

    public record VirtualEtfPreviewRequest(
            List<UniverseDto.SectorIndustrySelectionDto> sectorIndustrySelections
    ) {}

    public record CatalogHealthResponse(
            boolean pass,
            List<String> warnings,
            List<SectorHealth> sectors
    ) {}

    public record SectorHealth(
            String sector,
            int industryCount,
            int industryPassCount,
            boolean pass,
            List<IndustryHealth> industries
    ) {}

    public record IndustryHealth(
            String value,
            String label,
            int constituentCount,
            boolean pass,
            List<String> warnings
    ) {}
}
