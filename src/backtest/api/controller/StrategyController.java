package backtest.api.controller;

import backtest.api.dto.RuleGroupDto;
import backtest.api.dto.StrategyInfoDto;
import backtest.api.dto.UniverseDto;
import backtest.api.dto.UserStrategyRequestDto;
import backtest.api.dto.ValuationFilterDto;
import backtest.api.dto.ValuationStrategyGroupDto;
import backtest.api.export.PythonRule;
import backtest.api.export.PythonRuleExporter;
import backtest.api.service.StrategyRegistry;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import backtest.api.service.UserStrategyService;
import backtest.builder.RuleGroup;
import backtest.builder.Universe;
import backtest.builder.UserStrategyDefinition;
import backtest.builder.ValuationFilter;
import backtest.builder.ValuationStrategyGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Stream;

/**
 * 전략 목록 및 사용자 전략 CRUD.
 */
@RestController
@RequestMapping("/api")
public class StrategyController {

    private final StrategyRegistry strategyRegistry;
    private final UserStrategyService userStrategyService;

    public StrategyController(StrategyRegistry strategyRegistry, UserStrategyService userStrategyService) {
        this.strategyRegistry = strategyRegistry;
        this.userStrategyService = userStrategyService;
    }

    /**
     * GET /api/strategies - built-in + user 전략 목록 (source 필드로 구분)
     */
    @GetMapping("/strategies")
    public ResponseEntity<List<StrategyInfoDto>> getStrategies() {
        List<StrategyInfoDto> builtin = strategyRegistry.getAll().stream()
                .map(s -> new StrategyInfoDto(s.id(), s.name(), s.description(), s.paramNames(), "builtin"))
                .toList();
        List<StrategyInfoDto> user = userStrategyService.list().stream()
                .map(this::toInfoDto)
                .toList();
        List<StrategyInfoDto> all = Stream.concat(builtin.stream(), user.stream()).toList();
        return ResponseEntity.ok(all);
    }

    /**
     * GET /api/strategies/user - user 전략만
     */
    @GetMapping("/strategies/user")
    public ResponseEntity<List<StrategyInfoDto>> getUserStrategies() {
        List<StrategyInfoDto> list = userStrategyService.list().stream()
                .map(this::toInfoDto)
                .toList();
        return ResponseEntity.ok(list);
    }

    /**
     * GET /api/strategies/user/{id} - user 전략 상세
     */
    @GetMapping("/strategies/user/{id}")
    public ResponseEntity<UserStrategyDefinition> getUserStrategy(@PathVariable String id) {
        return userStrategyService.getById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * POST /api/strategies/user - 저장
     */
    @PostMapping("/strategies/user")
    public ResponseEntity<UserStrategyDefinition> saveUserStrategy(@Valid @RequestBody UserStrategyRequestDto request) {
        validateRules(request);
        UserStrategyDefinition def = toDefinition(null, request);
        UserStrategyDefinition saved = userStrategyService.save(def);
        return ResponseEntity.ok(saved);
    }

    /**
     * PUT /api/strategies/user/{id} - 수정
     */
    @PutMapping("/strategies/user/{id}")
    public ResponseEntity<UserStrategyDefinition> updateUserStrategy(
            @PathVariable String id,
            @Valid @RequestBody UserStrategyRequestDto request) {
        validateRules(request);
        UserStrategyDefinition def = toDefinition(id, request);
        UserStrategyDefinition updated = userStrategyService.update(id, def);
        return ResponseEntity.ok(updated);
    }

    /**
     * DELETE /api/strategies/user/{id}
     */
    @DeleteMapping("/strategies/user/{id}")
    public ResponseEntity<Void> deleteUserStrategy(@PathVariable String id) {
        userStrategyService.delete(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * GET /api/strategies/user/{id}/python-rules — "파이썬용 규칙 복사".
     *
     * <p>전략의 진입/청산 규칙을 파이썬이 읽는 JSON 으로 내보낸다. 사용자가 파이썬 화면의
     * "자바 규칙 JSON" 칸에 붙여넣으면, 저쪽이 자기 전략과 <b>대조해서 다르면 거부</b>한다.
     * 옮겨 적다 임계값 하나가 뒤집혀도 여기 성적이 그대로 붙던 구멍을 막는 것이 목적이다.
     *
     * <p>옮길 수 없는 규칙이 있으면 <b>조용히 빼지 않고</b> 400 으로 거부한다. 조용히 빠지면
     * 파이썬 대조는 통과하는데 실제로는 다른 전략이 된다.
     */
    @GetMapping("/strategies/user/{id}/python-rules")
    public ResponseEntity<?> exportPythonRules(@PathVariable String id) {
        UserStrategyDefinition def = userStrategyService.getById(id).orElse(null);
        if (def == null) return ResponseEntity.notFound().build();

        try {
            PythonRuleExporter.Result result = PythonRuleExporter.export(def);
            return ResponseEntity.ok(new PythonRuleExportDto(
                    def.name(),
                    prettyJson(result.rules()),
                    result.rules(),
                    result.protectiveExits(),
                    result.notes()));
        } catch (PythonRuleExporter.CannotExport e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "이 전략은 파이썬 규칙으로 옮길 수 없다.",
                    "reasons", e.reasons()));
        }
    }

    /**
     * @param strategyName    사용자가 어떤 전략을 복사했는지 확인용
     * @param json            클립보드에 넣을 문자열. 서버에서 만들어야 프론트마다 모양이 갈리지 않는다
     * @param rules           같은 내용의 객체 형태
     * @param protectiveExits 규칙이 아니라 파이썬 티커 설정으로 옮겨야 하는 것들
     * @param notes           사용자가 알아야 할 것 (필터를 진입에 합쳤다 등)
     */
    public record PythonRuleExportDto(
            String strategyName,
            String json,
            PythonRule.RuleSet rules,
            List<PythonRuleExporter.ProtectiveExit> protectiveExits,
            List<String> notes
    ) {}

    private static String prettyJson(PythonRule.RuleSet rules) {
        try {
            return new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(rules);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("규칙 JSON 을 만들지 못했습니다.", e);
        }
    }

    /**
     * Rule은 선택 사항이다. 하나도 없으면 기업가치/유니버스 조건으로 선별된 종목을
     * 매수 후 보유하는 전략이 된다(StrategyBuilder 참고).
     * 다만 그룹을 추가했다면 빈 그룹은 의미가 없으므로 조건이 최소 1개 있어야 한다.
     */
    private void validateRules(UserStrategyRequestDto request) {
        if (request.entryRuleGroups() != null) {
            for (RuleGroupDto g : request.entryRuleGroups()) {
                if (g.conditions() == null || g.conditions().isEmpty()) {
                    throw new IllegalArgumentException("Entry 그룹 \"" + g.name() + "\"에 조건이 최소 1개 필요합니다.");
                }
            }
        }
        if (request.exitRuleGroups() != null) {
            for (RuleGroupDto g : request.exitRuleGroups()) {
                if (g.conditions() == null || g.conditions().isEmpty()) {
                    throw new IllegalArgumentException("Exit 그룹 \"" + g.name() + "\"에 조건이 최소 1개 필요합니다.");
                }
            }
        }
    }

    private StrategyInfoDto toInfoDto(UserStrategyDefinition def) {
        return new StrategyInfoDto(
                def.id(),
                def.name(),
                def.description() != null ? def.description() : "Strategy Builder 전략",
                List.of("strategyId"),
                "user"
        );
    }

    private UserStrategyDefinition toDefinition(String id, UserStrategyRequestDto req) {
        long now = System.currentTimeMillis();
        double stopLoss = req.stopLossPct() > 0 ? req.stopLossPct() : 5;
        double takeProfit = req.takeProfitPct() > 0 ? req.takeProfitPct() : 15;
        double trailing = req.trailingStopPct() >= 0 ? req.trailingStopPct() : 0;
        Universe universe = toUniverse(req.universe());
        String valuationCombine = req.valuationCombine() != null && !req.valuationCombine().isBlank()
                ? req.valuationCombine() : "AND";

        List<ValuationStrategyGroup> valuationStrategyGroups;
        List<ValuationFilter> valuationFilters;
        if (req.valuationStrategyGroups() != null && !req.valuationStrategyGroups().isEmpty()) {
            valuationStrategyGroups = toValuationStrategyGroups(req.valuationStrategyGroups());
            valuationFilters = List.of();
        } else {
            valuationFilters = toValuationFilters(req.valuationFilters());
            if (valuationFilters.isEmpty()) {
                valuationStrategyGroups = List.of();
            } else {
                valuationStrategyGroups = List.of(new ValuationStrategyGroup(
                        "default-valuation-group",
                        "기본 기업가치 전략",
                        true,
                        valuationFilters
                ));
            }
        }

        List<RuleGroup> entryRuleGroups = toRuleGroups(req.entryRuleGroups());
        List<RuleGroup> exitRuleGroups = toRuleGroups(req.exitRuleGroups());
        return new UserStrategyDefinition(
                id,
                req.name(),
                req.description(),
                req.entryRules() != null ? req.entryRules() : List.of(),
                req.entryCombine() != null ? req.entryCombine() : backtest.builder.RuleCombineMode.AND,
                req.exitRules() != null ? req.exitRules() : List.of(),
                req.exitCombine() != null ? req.exitCombine() : backtest.builder.RuleCombineMode.OR,
                req.filters() != null ? req.filters() : List.of(),
                req.filterCombine() != null ? req.filterCombine() : backtest.builder.RuleCombineMode.AND,
                stopLoss, takeProfit, trailing,
                universe, valuationFilters, valuationCombine,
                valuationStrategyGroups,
                entryRuleGroups, exitRuleGroups,
                0, now
        );
    }

    private List<ValuationStrategyGroup> toValuationStrategyGroups(List<ValuationStrategyGroupDto> list) {
        if (list == null || list.isEmpty()) return List.of();
        return list.stream()
                .map(d -> new ValuationStrategyGroup(
                        d.id(),
                        d.name(),
                        d.enabled(),
                        toValuationFilters(d.conditions())
                ))
                .toList();
    }

    private List<RuleGroup> toRuleGroups(List<RuleGroupDto> list) {
        if (list == null || list.isEmpty()) return List.of();
        return list.stream()
                .map(d -> new RuleGroup(d.id(), d.name(), d.enabled(), d.conditions()))
                .toList();
    }

    private Universe toUniverse(UniverseDto dto) {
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
                dto.symbols() != null ? dto.symbols() : List.of(),
                dto.sectors() != null ? dto.sectors() : List.of(),
                dto.industries() != null ? dto.industries() : List.of(),
                dto.selectedSector(),
                dto.selectedIndustry(),
                dto.marketCapGroup(),
                dto.useVirtualEtf(),
                spec,
                selections
        );
    }

    private List<ValuationFilter> toValuationFilters(List<ValuationFilterDto> list) {
        if (list == null || list.isEmpty()) return List.of();
        List<ValuationFilter> result = new ArrayList<>();
        for (ValuationFilterDto d : list) {
            result.add(new ValuationFilter(
                    d.id(), d.metric(), d.operator(),
                    d.value(), d.minValue(), d.maxValue(), d.rankN(), d.weight(),
                    d.sortDirection(), d.nullHandling(), d.enabled()
            ));
        }
        return result;
    }
}
