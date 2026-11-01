package backtest.api.service;

import backtest.api.dto.UniverseDto;
import backtest.api.dto.VirtualEtfDefinitionDto;
import backtest.api.dto.VirtualEtfPreviewDto;
import backtest.engine.data.Timeframe;
import backtest.service.MarketDataService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Virtual ETF 구성 및 미리보기.
 */
@Service
public class VirtualEtfService {

    private static final double BASE_PRICE = 100.0;
    private static final String WEIGHTING = "EQUAL";
    /** 실행 허용 최소 구성 종목 수 (요구사항: 1개 이상이면 실행 가능) */
    private static final int MIN_EXECUTION_CONSTITUENTS = 1;
    /** 분산을 위한 권장 최소 구성 종목 수 (미달이어도 실행은 허용, warning만 제공) */
    private static final int RECOMMENDED_MIN_CONSTITUENTS = 7;

    private final IndustryCatalogService industryCatalog;
    private final MarketDataService marketDataService;

    public VirtualEtfService(IndustryCatalogService industryCatalog, MarketDataService marketDataService) {
        this.industryCatalog = industryCatalog;
        this.marketDataService = marketDataService;
    }

    /**
     * sector + (industry 또는 ANY) + marketCapGroup으로 Virtual ETF 미리보기 구성.
     * sector + ANY  : sector 전체 대표 20종 (또는 12~20) → sourceType=SECTOR
     * sector + 특정 : 해당 industry 대표 10종 (또는 7~10) → sourceType=INDUSTRY
     */
    public VirtualEtfPreviewDto preview(String sector, String industry, String marketCapGroup) {
        // 하위호환: 기존 호출은 asOfDate가 없으므로 "현재 시점" pool을 그대로 사용한다.
        return preview(sector, industry, marketCapGroup, null);
    }

    /**
     * (추가) asOfDate 기준으로 구성 종목을 결정하는 preview.
     * <p>
     * 수정 전: 구성 종목은 IndustryCatalogService의 "현재 pool"로 고정 → 과거 백테스트에서도 최신 구성으로 실행되어 survivorship bias 유발
     * 수정 후: historical constituent 데이터가 없으므로,
     * - 현재 pool에서 asOfDate 이전에 거래 가능(상장/데이터 존재)한 종목만 필터링하는 fallback을 적용한다.
     * - TODO: 실제 historical index constituent 데이터 소스 연동 필요
     */
    public VirtualEtfPreviewDto preview(String sector, String industry, String marketCapGroup, LocalDate asOfDate) {
        if (sector == null || sector.isBlank()) {
            throw new IllegalArgumentException("sector는 필수입니다.");
        }
        if (marketCapGroup == null || marketCapGroup.isBlank()) {
            throw new IllegalArgumentException("marketCapGroup은 필수입니다. (TOP | MID | SMALL)");
        }
        String effIndustry = (industry == null || industry.isBlank()) ? "ANY" : industry;

        if ("ANY".equalsIgnoreCase(effIndustry)) {
            // Sector ETF: sector 전체 대표 20종 (asOfDate 기준 거래 가능 종목만)
            List<String> pool = industryCatalog.getSectorConstituents(sector, marketCapGroup, asOfDate);
            if (pool.isEmpty()) {
                throw new IllegalArgumentException("선택한 sector/cap 그룹에 종목이 없습니다.");
            }
            int count = Math.min(20, pool.size());
            List<String> constituents = pool.subList(0, count);
            String displayName = sector + " Sector Virtual ETF (" + marketCapGroup.toUpperCase() + ", " + count + " holdings)";
            List<String> warnings = new ArrayList<>();

            if (count < RECOMMENDED_MIN_CONSTITUENTS) {
                warnings.add("선택한 sector의 종목 수가 " + count + "개뿐이라 분산 효과가 제한될 수 있습니다. (권장: " + RECOMMENDED_MIN_CONSTITUENTS + "개 이상)");
            }
            VirtualEtfPreviewDto.SelectionBreakdown breakdown = new VirtualEtfPreviewDto.SelectionBreakdown(
                    sector,
                    List.of("ANY"),
                    marketCapGroup.toUpperCase(),
                    count,
                    "SECTOR_ANY",
                    warnings
            );
            String summary = sector + " -> ANY (" + marketCapGroup.toUpperCase() + ")";
            return new VirtualEtfPreviewDto(
                    sector,
                    "ANY",
                    marketCapGroup.toUpperCase(),
                    "SECTOR_ANY",
                    count,
                    constituents,
                    displayName,
                    BASE_PRICE,
                    WEIGHTING,
                    summary,
                    List.of(breakdown)
            );
        } else {
            // Industry ETF: 해당 sector+industry 대표 10종 (asOfDate 기준 거래 가능 종목만)
            if (!industryCatalog.hasIndustryInSector(sector, effIndustry)) {
                throw new IllegalArgumentException("sector=" + sector + " 에 속하지 않는 industry: " + effIndustry);
            }
            List<String> pool = industryCatalog.getConstituents(effIndustry, marketCapGroup, asOfDate);
            if (pool.isEmpty()) {
                throw new IllegalArgumentException("선택한 industry에 해당하는 종목이 없습니다: " + effIndustry);
            }
            int count = Math.min(10, pool.size());
            List<String> constituents = pool.subList(0, count);
            String industryLabel = industryCatalog.resolveIndustryLabel(sector, effIndustry);
            String displayName = sector + " - " + industryLabel + " Virtual ETF (" + marketCapGroup.toUpperCase() + ", " + count + " holdings)";
            List<String> warnings = new ArrayList<>();

            if (count < RECOMMENDED_MIN_CONSTITUENTS) {
                warnings.add("선택한 industry의 종목 수가 " + count + "개뿐이라 분산 효과가 제한될 수 있습니다. (권장: " + RECOMMENDED_MIN_CONSTITUENTS + "개 이상)");
            }
            VirtualEtfPreviewDto.SelectionBreakdown breakdown = new VirtualEtfPreviewDto.SelectionBreakdown(
                    sector,
                    List.of(industryCatalog.resolveIndustryLabel(sector, effIndustry)),
                    marketCapGroup.toUpperCase(),
                    count,
                    "INDUSTRY_SINGLE",
                    warnings
            );
            String summary = sector + " -> " + industryLabel;
            return new VirtualEtfPreviewDto(
                    sector,
                    effIndustry,
                    marketCapGroup.toUpperCase(),
                    "INDUSTRY_SINGLE",
                    count,
                    constituents,
                    displayName,
                    BASE_PRICE,
                    WEIGHTING,
                    summary,
                    List.of(breakdown)
            );
        }
    }

    /**
     * SYMBOLS 모드에서 다중 종목을 하나의 synthetic Virtual ETF로 구성.
     * - basePrice=100
     * - weighting=EQUAL
     * - constituent 수익률 평균 누적 방식의 시계열은 VirtualEtfSeriesBuilder에서 생성
     */
    public VirtualEtfPreviewDto previewSymbols(List<String> symbols) {
        return previewSymbols(symbols, null);
    }

    /**
     * (추가) asOfDate 기준으로 SYMBOL_MULTI 구성을 필터링한다.
     */
    public VirtualEtfPreviewDto previewSymbols(List<String> symbols, LocalDate asOfDate) {
        List<String> normalized = new ArrayList<>();
        if (symbols != null) {
            Set<String> seen = new LinkedHashSet<>();
            for (String s : symbols) {
                if (s == null) continue;
                String t = s.trim();
                if (t.isBlank()) continue;
                if (seen.add(t)) normalized.add(t);
            }
        }
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Virtual ETF 를 구성할 종목이 없습니다. (symbols=0)");
        }

        List<String> warnings = new ArrayList<>();
        normalized = filterConstituentsAsOf(normalized, asOfDate, warnings);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Virtual ETF 를 구성할 종목이 없습니다. (asOfDate 필터링 후 0)");
        }
        if (normalized.size() < RECOMMENDED_MIN_CONSTITUENTS) {
            warnings.add("선택한 종목 수가 " + normalized.size() + "개뿐이라 분산 효과가 제한될 수 있습니다. (권장: " + RECOMMENDED_MIN_CONSTITUENTS + "개 이상)");
        }

        String displayName = "Virtual ETF (SYMBOL_MULTI, " + normalized.size() + " holdings)";
        String summary = "SYMBOLS -> " + String.join(", ", normalized);
        VirtualEtfPreviewDto.SelectionBreakdown breakdown = new VirtualEtfPreviewDto.SelectionBreakdown(
                "SYMBOLS",
                normalized,
                null,
                normalized.size(),
                "SYMBOL_MULTI",
                warnings
        );
        return new VirtualEtfPreviewDto(
                null,
                null,
                null,
                "SYMBOL_MULTI",
                normalized.size(),
                normalized,
                displayName,
                BASE_PRICE,
                WEIGHTING,
                summary,
                List.of(breakdown)
        );
    }

    /**
     * sectorIndustrySelections 기반 Virtual ETF 미리보기 (다중 섹터/다중 industry 지원).
     * <p>
     * - industries == ['ANY'] 인 블록은 sector 전체 pool + capGroup 사용
     * - 구체 industry 가 하나 이상인 블록은 해당 industry 들의 종목 합집합 사용 (capGroup 금지)
     */
    public VirtualEtfPreviewDto preview(List<UniverseDto.SectorIndustrySelectionDto> selections) {
        return preview(selections, null);
    }

    /**
     * (추가) asOfDate 기준으로 multi-selection Virtual ETF 구성을 필터링한다.
     */
    public VirtualEtfPreviewDto preview(List<UniverseDto.SectorIndustrySelectionDto> selections, LocalDate asOfDate) {
        if (selections == null || selections.isEmpty()) {
            throw new IllegalArgumentException("sectorIndustrySelections 는 1개 이상이어야 합니다.");
        }

        List<VirtualEtfPreviewDto.SelectionBreakdown> breakdowns = new ArrayList<>();
        Set<String> allConstituents = new LinkedHashSet<>();

        for (UniverseDto.SectorIndustrySelectionDto sel : selections) {
            if (sel == null || sel.sector() == null || sel.sector().isBlank()) {
                throw new IllegalArgumentException("각 selection 은 sector 가 필요합니다.");
            }
            List<String> industries = sel.industries() != null ? sel.industries() : List.of();
            if (industries.isEmpty()) {
                throw new IllegalArgumentException("sector=" + sel.sector() + " 의 industries 가 비어 있습니다.");
            }
            boolean hasAny = industries.stream().anyMatch(i -> "ANY".equalsIgnoreCase(i));
            boolean hasSpecific = industries.stream().anyMatch(i -> !"ANY".equalsIgnoreCase(i));
            if (hasAny && hasSpecific) {
                throw new IllegalArgumentException("sector=" + sel.sector() + " 블록에서 ANY 와 구체 industry 를 동시에 선택할 수 없습니다.");
            }

            List<String> warnings = new ArrayList<>();
            List<String> blockSymbols = new ArrayList<>();
            String capGroup = sel.capGroup();

            if (hasAny) {
                if (capGroup == null || capGroup.isBlank()) {
                    throw new IllegalArgumentException("sector=" + sel.sector() + " 의 ANY 블록에는 capGroup 이 필요합니다.");
                }
                // asOfDate 기준 거래 가능 종목 풀에서 capGroup 선택
                List<String> pool = industryCatalog.getSectorConstituents(sel.sector(), capGroup, asOfDate);
                if (pool.isEmpty()) {
                    List<String> fallbackPool = industryCatalog.getSectorConstituents(sel.sector(), "TOP", asOfDate);
                    if (!fallbackPool.isEmpty()) {
                        warnings.add("capGroup=" + capGroup + " 조건(asOfDate=" + asOfDate + ")에서 종목이 없어 TOP으로 fallback 했습니다.");
                        pool = fallbackPool;
                        capGroup = "TOP";
                    } else {
                        warnings.add("sector=" + sel.sector() + ", capGroup=" + capGroup + " 에 해당하는 거래 가능 종목이 없습니다. (asOfDate=" + asOfDate + ")");
                    }
                }
                int take = Math.min(20, pool.size());
                List<String> limited = take > 0 ? pool.subList(0, take) : List.of();
                blockSymbols.addAll(limited);
                if (!limited.isEmpty() && limited.size() < RECOMMENDED_MIN_CONSTITUENTS) {
                    warnings.add("sector=" + sel.sector() + " 구성 종목 수가 " + limited.size() + "개뿐이라 분산 효과가 제한될 수 있습니다.");
                }
                breakdowns.add(new VirtualEtfPreviewDto.SelectionBreakdown(
                        sel.sector(),
                        List.of("ANY"),
                        capGroup.toUpperCase(),
                        limited.size(),
                        "SECTOR_ANY",
                        warnings
                ));
            } else {
                if (capGroup != null && !capGroup.isBlank()) {
                    throw new IllegalArgumentException("sector=" + sel.sector() + " 의 구체 industry 블록에는 capGroup 을 사용할 수 없습니다.");
                }
                List<String> normalizedIndustries = industries.stream().distinct().toList();
                for (String ind : normalizedIndustries) {
                    if (!industryCatalog.hasIndustryInSector(sel.sector(), ind)) {
                        throw new IllegalArgumentException("sector=" + sel.sector() + " 에 속하지 않는 industry: " + ind);
                    }
                    // asOfDate 기준 거래 가능 종목만 풀에 포함
                    List<String> pool = industryCatalog.getConstituents(ind, "TOP", asOfDate);
                    if (pool.isEmpty()) {
                        warnings.add("industry=" + ind + " 에 해당하는 거래 가능 종목이 없습니다. (asOfDate=" + asOfDate + ")");
                    }
                    blockSymbols.addAll(pool);
                }
                List<String> uniqueBlock = blockSymbols.stream().distinct().toList();
                List<String> labels = normalizedIndustries.stream()
                        .map(v -> industryCatalog.resolveIndustryLabel(sel.sector(), v))
                        .toList();
                if (!uniqueBlock.isEmpty() && uniqueBlock.size() < RECOMMENDED_MIN_CONSTITUENTS) {
                    warnings.add("sector=" + sel.sector() + " 구성 종목 수가 " + uniqueBlock.size() + "개뿐이라 분산 효과가 제한될 수 있습니다.");
                }
                breakdowns.add(new VirtualEtfPreviewDto.SelectionBreakdown(
                        sel.sector(),
                        labels,
                        null,
                        uniqueBlock.size(),
                        normalizedIndustries.size() == 1 ? "INDUSTRY_SINGLE" : "INDUSTRY_MULTI",
                        warnings
                ));
                blockSymbols = new ArrayList<>(uniqueBlock);
            }

            allConstituents.addAll(blockSymbols);
        }

        List<String> finalConstituents = new ArrayList<>(allConstituents);
        if (finalConstituents.size() < MIN_EXECUTION_CONSTITUENTS) {
            throw new IllegalArgumentException("Virtual ETF 를 구성할 종목이 없습니다. (constituents=0)");
        }

        String overallSourceType = determineSourceType(selections);
        String summary = buildSelectionSummary(selections, industryCatalog);
        String displayName = "Virtual ETF (" + overallSourceType + ", " + finalConstituents.size() + " holdings)";

        // 단일 selection인 경우, legacy 필드(sector/industry/marketCapGroup)도 채워 하위호환/표시를 개선한다.
        String legacySector = null;
        String legacyIndustry = null;
        String legacyCapGroup = null;
        if (selections.size() == 1) {
            UniverseDto.SectorIndustrySelectionDto sel = selections.get(0);
            legacySector = sel.sector();
            List<String> inds = sel.industries() != null ? sel.industries() : List.of();
            if (inds.size() == 1 && "ANY".equalsIgnoreCase(inds.get(0))) {
                legacyIndustry = "ANY";
                legacyCapGroup = sel.capGroup() != null ? sel.capGroup().toUpperCase() : null;
            } else if (inds.size() == 1) {
                legacyIndustry = inds.get(0);
                legacyCapGroup = null;
            }
        }

        return new VirtualEtfPreviewDto(
                legacySector,
                legacyIndustry,
                legacyCapGroup,
                overallSourceType,
                finalConstituents.size(),
                finalConstituents,
                displayName,
                BASE_PRICE,
                WEIGHTING,
                summary,
                breakdowns
        );
    }

    /**
     * Resolver/Engine용 정의 DTO 생성.
     */
    public VirtualEtfDefinitionDto toDefinition(VirtualEtfPreviewDto preview) {
        return toDefinition(preview, null);
    }

    /**
     * (추가) asOfDate 포함하여 definition 생성.
     */
    public VirtualEtfDefinitionDto toDefinition(VirtualEtfPreviewDto preview, LocalDate asOfDate) {
        return new VirtualEtfDefinitionDto(
                true,
                preview.displayName(),
                preview.basePrice(),
                preview.weighting(),
                preview.constituents(),
                asOfDate != null ? asOfDate.toString() : null,
                preview.sector(),
                preview.industry(),
                preview.marketCapGroup(),
                preview.sourceType(),
                preview.constituentCount(),
                preview.selectionSummary(),
                preview.selectionBreakdown()
        );
    }

    private static String determineSourceType(List<UniverseDto.SectorIndustrySelectionDto> selections) {
        if (selections.size() == 1) {
            UniverseDto.SectorIndustrySelectionDto sel = selections.get(0);
            List<String> industries = sel.industries() != null ? sel.industries() : List.of();
            boolean hasAny = industries.stream().anyMatch(i -> "ANY".equalsIgnoreCase(i));
            if (hasAny) {
                return "SECTOR_ANY";
            }
            if (industries.size() == 1) {
                return "INDUSTRY_SINGLE";
            }
            if (industries.size() > 1) {
                return "INDUSTRY_MULTI";
            }
        }
        return "SECTOR_MULTI_MIXED";
    }

    private static String buildSelectionSummary(List<UniverseDto.SectorIndustrySelectionDto> selections) {
        return buildSelectionSummary(selections, null);
    }

    private static String buildSelectionSummary(List<UniverseDto.SectorIndustrySelectionDto> selections, IndustryCatalogService catalog) {
        return selections.stream()
                .map(sel -> {
                    List<String> industries = sel.industries() != null ? sel.industries() : List.of();
                    String indPart = industries.stream()
                            .map(i -> {
                                if ("ANY".equalsIgnoreCase(i)) return "ANY";
                                return catalog != null ? catalog.resolveIndustryLabel(sel.sector(), i) : i;
                            })
                            .collect(Collectors.joining(", "));
                    String capPart = sel.capGroup() != null && !sel.capGroup().isBlank()
                            ? " (" + sel.capGroup().toUpperCase() + ")"
                            : "";
                    return sel.sector() + " -> " + indPart + capPart;
                })
                .collect(Collectors.joining(" | "));
    }

    /**
     * asOfDate 기준 구성 종목 필터링(fallback).
     *
     * 요구사항(하위 호환 + historical 구성 데이터 미지원 시 처리):
     * - 실제 S&P500 historical constituent(편입/편출) 데이터를 조회할 수 없으므로,
     *   "현재 pool"에서 asOfDate 이전에 상장/거래 가능했던 종목만 남긴다.
     *
     * 구현상 제약:
     * - IPO date를 직접 보유하지 않으므로, asOfDate 근처(최근 2주) 일봉 데이터 존재 여부로 거래 가능 여부를 근사한다.
     * - TODO: 진짜 IPO date / historical constituent 데이터 소스 연동 필요
     */
    private List<String> filterConstituentsAsOf(List<String> candidates, LocalDate asOfDate, List<String> warnings) {
        if (asOfDate == null || candidates == null || candidates.isEmpty()) {
            return candidates != null ? candidates : List.of();
        }
        /*
         * 성능/안정성:
         * - 외부 데이터(yahoo/alphavantage)로 매 ticker마다 네트워크 호출을 하면 요청이 매우 느려질 수 있다.
         * - 따라서 아래 fallback 필터링은 "best-effort"로 제한한다.
         *   - sample(synthetic) 데이터면 IPO/상장일 판단 자체가 의미 없으므로 필터링을 생략
         *   - 외부 데이터인 경우에도 최대 N개만 검사하고, 나머지는 유지 + 경고로 표시한다.
         *
         * TODO: IPO date / historical constituent 데이터 소스 연동 시 이 제한 로직을 제거/대체
         */
        LocalDate from = asOfDate.minusDays(14);

        // sample(synthetic) 데이터인 경우: 필터링 생략 (항상 데이터가 생성되므로 편향 제거 효과 없음)
        try {
            String probe = candidates.stream().filter(Objects::nonNull).map(String::trim).filter(s -> !s.isBlank()).findFirst().orElse(null);
            if (probe != null) {
                var probeRes = marketDataService.load(probe, Timeframe.D1, from, asOfDate);
                if (probeRes != null && probeRes.priceMode() == backtest.service.data.CandlePriceMode.SYNTHETIC) {
                    warnings.add("asOfDate 필터링을 생략했습니다: synthetic(sample) 데이터에서는 IPO/상장일 판별이 불가능합니다.");
                    warnings.add("TODO: 실제 historical constituent/IPO date 데이터 연동 필요");
                    return candidates;
                }
            }
        } catch (Exception ignored) {
            // probe 실패는 필터링 시도 자체를 막지 않는다.
        }

        final int MAX_CHECKS = 6;
        int checks = 0;
        List<String> kept = new ArrayList<>();
        List<String> dropped = new ArrayList<>();
        List<String> unchecked = new ArrayList<>();

        for (String t : candidates) {
            if (t == null || t.isBlank()) continue;
            String ticker = t.trim();
            if (ticker.isBlank()) continue;

            if (checks >= MAX_CHECKS) {
                unchecked.add(ticker);
                kept.add(ticker);
                continue;
            }

            checks++;
            boolean ok = hasAnyDailyDataInRange(ticker, from, asOfDate);
            if (ok) kept.add(ticker);
            else dropped.add(ticker);
        }

        if (!dropped.isEmpty()) {
            warnings.add("asOfDate=" + asOfDate + " 기준 데이터가 없는 종목을 제외했습니다(IPO/상장 전 가능성): " + String.join(", ", dropped));
            warnings.add("TODO: historical constituent/IPO date 데이터 연동 필요 (현재는 데이터 존재 여부로 근사)");
        }
        if (!unchecked.isEmpty()) {
            warnings.add("asOfDate 필터링은 성능을 위해 일부(" + MAX_CHECKS + "개) 티커에만 best-effort로 적용했습니다. 미검사 티커는 유지됩니다.");
        }
        return kept;
    }

    private boolean hasAnyDailyDataInRange(String ticker, LocalDate start, LocalDate end) {
        try {
            // 일봉 기준으로 해당 구간 내 데이터가 1개라도 있으면 "상장/거래 가능"으로 간주
            var res = marketDataService.load(ticker, Timeframe.D1, start, end);
            return res != null && res.bars() != null && !res.bars().isEmpty();
        } catch (Exception ignored) {
            return false;
        }
    }
}
