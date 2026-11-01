package backtest.api.service;

import backtest.builder.RuleCombineMode;
import backtest.builder.RuleDefinition;
import backtest.builder.RuleGroup;
import backtest.builder.Universe;
import backtest.builder.UserStrategyDefinition;
import backtest.builder.ValuationFilter;
import backtest.builder.ValuationStrategyGroup;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * 사용자 전략 JSON 파일 저장/조회.
 * strategies/user/{id}.json
 */
@Service
public class UserStrategyService {

    private static final String USER_DIR = "strategies/user";
    private final ObjectMapper mapper;
    private Path baseDir;

    public UserStrategyService() {
        this.mapper = new ObjectMapper()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .enable(SerializationFeature.INDENT_OUTPUT);
    }

    @PostConstruct
    public void init() {
        baseDir = Path.of(USER_DIR);
        try {
            Files.createDirectories(baseDir);
        } catch (IOException e) {
            throw new RuntimeException("strategies/user 디렉터리 생성 실패", e);
        }
    }

    public List<UserStrategyDefinition> list() {
        try {
            if (!Files.exists(baseDir)) return List.of();
            List<UserStrategyDefinition> result = new ArrayList<>();
            try (var stream = Files.list(baseDir)) {
                for (Path p : stream.filter(f -> f.toString().endsWith(".json")).toList()) {
                    try {
                        UserStrategyDefinition def = read(p);
                        if (def != null) result.add(def);
                    } catch (Exception ignored) { /* skip invalid */ }
                }
            }
            result.sort(Comparator.comparing(UserStrategyDefinition::updatedAt).reversed());
            return result;
        } catch (IOException e) {
            throw new RuntimeException("전략 목록 조회 실패", e);
        }
    }

    public Optional<UserStrategyDefinition> getById(String id) {
        if (id == null || id.isBlank()) return Optional.empty();
        Path p = baseDir.resolve(sanitize(id) + ".json");
        if (!Files.exists(p)) return Optional.empty();
        try {
            return Optional.ofNullable(read(p));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    public UserStrategyDefinition save(UserStrategyDefinition def) {
        String id = def.id();
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
            def = withId(def, id);
        }
        long now = System.currentTimeMillis();
        def = new UserStrategyDefinition(
                id,
                def.name(),
                def.description(),
                def.entryRules(),
                def.entryCombine(),
                def.exitRules(),
                def.exitCombine(),
                def.filters(),
                def.filterCombine(),
                def.stopLossPct(),
                def.takeProfitPct(),
                def.trailingStopPct(),
                def.universe(),
                def.valuationFilters(),
                def.valuationCombine(),
                def.valuationStrategyGroups(),
                def.entryRuleGroups(),
                def.exitRuleGroups(),
                def.createdAt() > 0 ? def.createdAt() : now,
                now
        );
        Path p = baseDir.resolve(sanitize(id) + ".json");
        try {
            mapper.writeValue(p.toFile(), toMap(def));
            return def;
        } catch (IOException e) {
            throw new RuntimeException("전략 저장 실패: " + id, e);
        }
    }

    public UserStrategyDefinition update(String id, UserStrategyDefinition def) {
        Optional<UserStrategyDefinition> existing = getById(id);
        if (existing.isEmpty()) throw new IllegalArgumentException("전략을 찾을 수 없습니다: " + id);
        UserStrategyDefinition prev = existing.get();
        return save(new UserStrategyDefinition(
                id,
                def.name() != null ? def.name() : prev.name(),
                def.description() != null ? def.description() : prev.description(),
                def.entryRules() != null && !def.entryRules().isEmpty() ? def.entryRules() : prev.entryRules(),
                def.entryCombine() != null ? def.entryCombine() : prev.entryCombine(),
                def.exitRules() != null && !def.exitRules().isEmpty() ? def.exitRules() : prev.exitRules(),
                def.exitCombine() != null ? def.exitCombine() : prev.exitCombine(),
                def.filters() != null ? def.filters() : prev.filters(),
                def.filterCombine() != null ? def.filterCombine() : prev.filterCombine(),
                def.stopLossPct() >= 0 ? def.stopLossPct() : prev.stopLossPct(),
                def.takeProfitPct() >= 0 ? def.takeProfitPct() : prev.takeProfitPct(),
                def.trailingStopPct() >= 0 ? def.trailingStopPct() : prev.trailingStopPct(),
                def.universe() != null ? def.universe() : prev.universe(),
                def.valuationFilters() != null ? def.valuationFilters() : prev.valuationFilters(),
                def.valuationCombine() != null ? def.valuationCombine() : prev.valuationCombine(),
                def.valuationStrategyGroups() != null ? def.valuationStrategyGroups() : prev.valuationStrategyGroups(),
                def.entryRuleGroups() != null ? def.entryRuleGroups() : prev.entryRuleGroups(),
                def.exitRuleGroups() != null ? def.exitRuleGroups() : prev.exitRuleGroups(),
                prev.createdAt(),
                System.currentTimeMillis()
        ));
    }

    public void delete(String id) {
        if (id == null || id.isBlank()) return;
        Path p = baseDir.resolve(sanitize(id) + ".json");
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            throw new RuntimeException("전략 삭제 실패: " + id, e);
        }
    }

    private UserStrategyDefinition read(Path p) throws IOException {
        @SuppressWarnings("unchecked")
        Map<String, Object> map = mapper.readValue(p.toFile(), Map.class);
        return fromMap(map);
    }

    @SuppressWarnings("unchecked")
    private UserStrategyDefinition fromMap(Map<String, Object> m) {
        String id = (String) m.get("id");
        String name = (String) m.get("name");
        String description = (String) m.get("description");
        List<RuleDefinition> entryRules = parseRules((List<?>) m.get("entryRules"));
        RuleCombineMode entryCombine = parseMode((String) m.get("entryCombine"));
        List<RuleDefinition> exitRules = parseRules((List<?>) m.get("exitRules"));
        RuleCombineMode exitCombine = parseMode((String) m.get("exitCombine"));
        List<RuleDefinition> filters = parseRules((List<?>) m.get("filters"));
        RuleCombineMode filterCombine = parseMode((String) m.get("filterCombine"));
        double stopLossPct = num(m.get("stopLossPct"), 5);
        double takeProfitPct = num(m.get("takeProfitPct"), 15);
        double trailingStopPct = num(m.get("trailingStopPct"), 0);
        Universe universe = parseUniverse(m.get("universe"));
        List<ValuationFilter> valuationFilters = parseValuationFilters((List<?>) m.get("valuationFilters"));
        String valuationCombine = m.get("valuationCombine") != null ? String.valueOf(m.get("valuationCombine")) : "AND";
        List<ValuationStrategyGroup> valuationStrategyGroups = parseValuationStrategyGroups((List<?>) m.get("valuationStrategyGroups"));
        if (valuationStrategyGroups.isEmpty() && !valuationFilters.isEmpty()) {
            valuationStrategyGroups = List.of(new ValuationStrategyGroup(
                    "default-valuation-group",
                    "기본 기업가치 전략",
                    true,
                    valuationFilters
            ));
        }
        List<RuleGroup> entryRuleGroups = parseRuleGroups((List<?>) m.get("entryRuleGroups"));
        List<RuleGroup> exitRuleGroups = parseRuleGroups((List<?>) m.get("exitRuleGroups"));
        long createdAt = longNum(m.get("createdAt"), 0);
        long updatedAt = longNum(m.get("updatedAt"), System.currentTimeMillis());

        return new UserStrategyDefinition(
                id, name, description,
                entryRules, entryCombine,
                exitRules, exitCombine,
                filters, filterCombine,
                stopLossPct, takeProfitPct, trailingStopPct,
                universe, valuationFilters, valuationCombine,
                valuationStrategyGroups,
                entryRuleGroups, exitRuleGroups,
                createdAt, updatedAt
        );
    }

    @SuppressWarnings("unchecked")
    private List<ValuationStrategyGroup> parseValuationStrategyGroups(List<?> list) {
        if (list == null) return List.of();
        List<ValuationStrategyGroup> result = new ArrayList<>();
        for (Object o : list) {
            if (!(o instanceof Map)) continue;
            Map<String, Object> m = (Map<String, Object>) o;
            String gid = m.get("id") != null ? String.valueOf(m.get("id")) : UUID.randomUUID().toString();
            String name = m.get("name") != null ? String.valueOf(m.get("name")) : "Group";
            Boolean enabled = m.get("enabled") instanceof Boolean b ? b : true;
            List<ValuationFilter> conditions = parseValuationFilters((List<?>) m.get("conditions"));
            result.add(new ValuationStrategyGroup(gid, name, enabled, conditions));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<RuleGroup> parseRuleGroups(List<?> list) {
        if (list == null) return List.of();
        List<RuleGroup> result = new ArrayList<>();
        for (Object o : list) {
            if (!(o instanceof Map)) continue;
            Map<String, Object> m = (Map<String, Object>) o;
            String gid = m.get("id") != null ? String.valueOf(m.get("id")) : UUID.randomUUID().toString();
            String name = m.get("name") != null ? String.valueOf(m.get("name")) : "Group";
            Boolean enabled = m.get("enabled") instanceof Boolean b ? b : true;
            List<RuleDefinition> conditions = parseRules((List<?>) m.get("conditions"));
            result.add(new RuleGroup(gid, name, enabled, conditions));
        }
        return result;
    }

    private Universe parseUniverse(Object o) {
        if (o == null || !(o instanceof Map)) return Universe.all();
        @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) o;
        String mode = m.get("mode") != null ? String.valueOf(m.get("mode")) : "ALL";
        List<String> symbols = m.get("symbols") instanceof List<?> list
                ? list.stream().map(String::valueOf).toList() : List.of();
        List<String> sectors = m.get("sectors") instanceof List<?> list
                ? list.stream().map(String::valueOf).toList() : List.of();
        List<String> industries = m.get("industries") instanceof List<?> list
                ? list.stream().map(String::valueOf).toList() : List.of();
        String selectedSector = m.get("selectedSector") != null ? String.valueOf(m.get("selectedSector")) : null;
        String selectedIndustry = m.get("selectedIndustry") != null ? String.valueOf(m.get("selectedIndustry")) : null;
        String marketCapGroup = m.get("marketCapGroup") != null ? String.valueOf(m.get("marketCapGroup")) : null;
        Boolean useVirtualEtf = m.get("useVirtualEtf") instanceof Boolean b ? b : null;
        Universe.VirtualEtfSpec virtualEtf = parseVirtualEtfSpec(m.get("virtualEtf"));
        List<Universe.SectorIndustrySelection> selections = parseSectorIndustrySelections(m.get("sectorIndustrySelections"));
        return new Universe(mode, symbols, sectors, industries, selectedSector, selectedIndustry, marketCapGroup, useVirtualEtf, virtualEtf, selections);
    }

    @SuppressWarnings("unchecked")
    private List<Universe.SectorIndustrySelection> parseSectorIndustrySelections(Object o) {
        if (o == null || !(o instanceof List<?> list)) return List.of();
        List<Universe.SectorIndustrySelection> out = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof Map)) continue;
            Map<String, Object> m = (Map<String, Object>) item;
            String sector = m.get("sector") != null ? String.valueOf(m.get("sector")) : null;
            List<String> industries = m.get("industries") instanceof List<?> ilist
                    ? ilist.stream().map(String::valueOf).toList()
                    : List.of();
            String capGroup = m.get("capGroup") != null ? String.valueOf(m.get("capGroup")) : null;
            if (sector == null || sector.isBlank()) continue;
            out.add(new Universe.SectorIndustrySelection(sector, industries, capGroup));
        }
        return List.copyOf(out);
    }

    @SuppressWarnings("unchecked")
    private Universe.VirtualEtfSpec parseVirtualEtfSpec(Object o) {
        if (o == null || !(o instanceof Map)) return null;
        Map<String, Object> m = (Map<String, Object>) o;
        Boolean enabled = m.get("enabled") instanceof Boolean b ? b : Boolean.FALSE;
        if (!Boolean.TRUE.equals(enabled)) return null;
        double basePrice = m.get("basePrice") instanceof Number n ? n.doubleValue() : 100.0;
        String weighting = m.get("weighting") != null ? String.valueOf(m.get("weighting")) : "EQUAL";
        int constituentCount = m.get("constituentCount") instanceof Number n ? n.intValue() : 0;
        List<String> constituents = m.get("constituents") instanceof List<?> list
                ? list.stream().map(String::valueOf).toList() : List.of();
        String displayName = m.get("displayName") != null ? String.valueOf(m.get("displayName")) : null;
        return new Universe.VirtualEtfSpec(enabled, basePrice, weighting, constituentCount, constituents, displayName);
    }

    @SuppressWarnings("unchecked")
    private List<ValuationFilter> parseValuationFilters(List<?> list) {
        if (list == null) return List.of();
        List<ValuationFilter> result = new ArrayList<>();
        for (Object o : list) {
            if (!(o instanceof Map)) continue;
            Map<String, Object> m = (Map<String, Object>) o;
            result.add(new ValuationFilter(
                    (String) m.get("id"),
                    (String) m.get("metric"),
                    (String) m.get("operator"),
                    m.get("value") instanceof Number n ? n.doubleValue() : null,
                    m.get("minValue") instanceof Number n ? n.doubleValue() : null,
                    m.get("maxValue") instanceof Number n ? n.doubleValue() : null,
                    m.get("rankN") instanceof Number n ? n.intValue() : null,
                    m.get("weight") instanceof Number n ? n.doubleValue() : null,
                    (String) m.get("sortDirection"),
                    (String) m.get("nullHandling"),
                    m.get("enabled") instanceof Boolean b ? b : true
            ));
        }
        return result;
    }

    private List<RuleDefinition> parseRules(List<?> list) {
        if (list == null) return List.of();
        List<RuleDefinition> result = new ArrayList<>();
        for (Object o : list) {
            if (o instanceof Map<?, ?> map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> m = (Map<String, Object>) map;
                String ind = (String) m.get("indicator");
                Object paramsObj = m.get("params");
                Map<String, Object> params = paramsObj instanceof Map ? (Map<String, Object>) paramsObj : Map.of();
                String cond = (String) m.get("condition");
                Double value = m.get("value") instanceof Number n ? n.doubleValue() : null;
                RuleCombineMode combine = m.containsKey("combineMode") ? parseMode((String) m.get("combineMode")) : null;
                result.add(new RuleDefinition(ind, params, cond, value, combine));
            }
        }
        return result;
    }

    private RuleCombineMode parseMode(String s) {
        if (s == null) return RuleCombineMode.AND;
        return "OR".equalsIgnoreCase(s) ? RuleCombineMode.OR : RuleCombineMode.AND;
    }

    private double num(Object o, double def) {
        if (o instanceof Number n) return n.doubleValue();
        return def;
    }

    private long longNum(Object o, long def) {
        if (o instanceof Number n) return n.longValue();
        return def;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> toMap(UserStrategyDefinition def) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", def.id());
        m.put("name", def.name());
        m.put("description", def.description());
        m.put("entryRules", def.entryRules().stream().map(this::ruleToMap).toList());
        m.put("entryCombine", def.entryCombine().name());
        m.put("exitRules", def.exitRules().stream().map(this::ruleToMap).toList());
        m.put("exitCombine", def.exitCombine().name());
        m.put("filters", def.filters().stream().map(this::ruleToMap).toList());
        m.put("filterCombine", def.filterCombine().name());
        m.put("stopLossPct", def.stopLossPct());
        m.put("takeProfitPct", def.takeProfitPct());
        m.put("trailingStopPct", def.trailingStopPct());
        if (def.universe() != null) m.put("universe", universeToMap(def.universe()));
        if (def.valuationFilters() != null && !def.valuationFilters().isEmpty()) {
            m.put("valuationFilters", def.valuationFilters().stream().map(this::valuationFilterToMap).toList());
        }
        m.put("valuationCombine", def.valuationCombine());
        if (def.valuationStrategyGroups() != null && !def.valuationStrategyGroups().isEmpty()) {
            m.put("valuationStrategyGroups", def.valuationStrategyGroups().stream().map(this::valuationStrategyGroupToMap).toList());
        }
        if (def.entryRuleGroups() != null && !def.entryRuleGroups().isEmpty()) {
            m.put("entryRuleGroups", def.entryRuleGroups().stream().map(this::ruleGroupToMap).toList());
        }
        if (def.exitRuleGroups() != null && !def.exitRuleGroups().isEmpty()) {
            m.put("exitRuleGroups", def.exitRuleGroups().stream().map(this::ruleGroupToMap).toList());
        }
        m.put("createdAt", def.createdAt());
        m.put("updatedAt", def.updatedAt());
        return m;
    }

    private Map<String, Object> ruleGroupToMap(RuleGroup g) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", g.id());
        m.put("name", g.name());
        m.put("enabled", g.enabled());
        m.put("conditions", g.conditions().stream().map(this::ruleToMap).toList());
        return m;
    }

    private Map<String, Object> universeToMap(Universe u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("mode", u.mode());
        m.put("symbols", u.symbols());
        m.put("sectors", u.sectors());
        if (u.industries() != null && !u.industries().isEmpty()) m.put("industries", u.industries());
        if (u.selectedIndustry() != null) m.put("selectedIndustry", u.selectedIndustry());
        if (u.marketCapGroup() != null) m.put("marketCapGroup", u.marketCapGroup());
        if (Boolean.TRUE.equals(u.useVirtualEtf())) m.put("useVirtualEtf", true);
        // (버그 수정/하위호환)
        // - 수정 전: sectorIndustrySelections를 저장하지 않아, 저장 직후에는 값이 보이더라도
        //   파일로 저장/재로딩 후에는 selections가 비어 Virtual ETF 실행이 실패할 수 있었음.
        // - 수정 후: selections를 함께 저장하여 INDUSTRIES 모드 Virtual ETF 구성이 유지되도록 한다.
        if (u.sectorIndustrySelections() != null && !u.sectorIndustrySelections().isEmpty()) {
            List<Map<String, Object>> sels = new ArrayList<>();
            for (Universe.SectorIndustrySelection s : u.sectorIndustrySelections()) {
                if (s == null) continue;
                Map<String, Object> sm = new LinkedHashMap<>();
                sm.put("sector", s.sector());
                sm.put("industries", s.industries());
                if (s.capGroup() != null) sm.put("capGroup", s.capGroup());
                sels.add(sm);
            }
            m.put("sectorIndustrySelections", sels);
        }
        if (u.virtualEtf() != null) {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("enabled", u.virtualEtf().enabled());
            v.put("basePrice", u.virtualEtf().basePrice());
            v.put("weighting", u.virtualEtf().weighting());
            v.put("constituentCount", u.virtualEtf().constituentCount());
            v.put("constituents", u.virtualEtf().constituents());
            if (u.virtualEtf().displayName() != null) v.put("displayName", u.virtualEtf().displayName());
            m.put("virtualEtf", v);
        }
        return m;
    }

    private Map<String, Object> valuationFilterToMap(ValuationFilter v) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", v.id());
        m.put("metric", v.metric());
        m.put("operator", v.operator());
        if (v.value() != null) m.put("value", v.value());
        if (v.minValue() != null) m.put("minValue", v.minValue());
        if (v.maxValue() != null) m.put("maxValue", v.maxValue());
        if (v.rankN() != null) m.put("rankN", v.rankN());
        if (v.weight() != null) m.put("weight", v.weight());
        m.put("sortDirection", v.sortDirection());
        m.put("nullHandling", v.nullHandling());
        m.put("enabled", v.enabled());
        return m;
    }

    private Map<String, Object> valuationStrategyGroupToMap(ValuationStrategyGroup g) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", g.id());
        m.put("name", g.name());
        m.put("enabled", g.enabled());
        m.put("conditions", g.conditions().stream().map(this::valuationFilterToMap).toList());
        return m;
    }

    private Map<String, Object> ruleToMap(RuleDefinition r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("indicator", r.indicator());
        m.put("params", r.params());
        m.put("condition", r.condition());
        if (r.value() != null) m.put("value", r.value());
        if (r.combineMode() != null) m.put("combineMode", r.combineMode().name());
        return m;
    }

    private UserStrategyDefinition withId(UserStrategyDefinition def, String id) {
        return new UserStrategyDefinition(
                id, def.name(), def.description(),
                def.entryRules(), def.entryCombine(),
                def.exitRules(), def.exitCombine(),
                def.filters(), def.filterCombine(),
                def.stopLossPct(), def.takeProfitPct(), def.trailingStopPct(),
                def.universe(), def.valuationFilters(), def.valuationCombine(),
                def.valuationStrategyGroups(), def.entryRuleGroups(), def.exitRuleGroups(),
                def.createdAt(), def.updatedAt()
        );
    }

    private static String sanitize(String id) {
        return id.replaceAll("[^a-zA-Z0-9_-]", "_");
    }
}
