package backtest.api.service;

import backtest.api.dto.*;
import backtest.api.validation.BarValidator;
import backtest.engine.Bar;
import backtest.engine.ExitMeta;
import backtest.engine.data.Timeframe;
import backtest.engine.*;
import backtest.engine.EventDrivenBacktestEngine;
import backtest.engine.VirtualEtfSeriesBuilder;
import backtest.engine.event.EventBus;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.log.BacktestLogCollector;
import backtest.engine.log.LogExporter;
import backtest.engine.regime.*;
import backtest.engine.risk.RiskEngine;
import backtest.service.MarketDataService;
import backtest.service.StrategyComparisonService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 백테스트 API 비즈니스 로직.
 */
@Service
public class BacktestApiService {

    private final UserStrategyService userStrategyService;
    private final MarketDataService marketDataService;
    private final UniverseResolverService universeResolverService;
    private final backtest.service.FundamentalDataService fundamentalDataService;

    public BacktestApiService(UserStrategyService userStrategyService, MarketDataService marketDataService,
                              UniverseResolverService universeResolverService,
                              backtest.service.FundamentalDataService fundamentalDataService) {
        this.userStrategyService = userStrategyService;
        this.marketDataService = marketDataService;
        this.universeResolverService = universeResolverService;
        this.fundamentalDataService = fundamentalDataService;
    }

    /**
     * 기업가치 규칙용 재무 데이터를 조회한다.
     * 종목을 특정할 수 없으면(Virtual ETF 등) 빈 lookup을 돌려준다.
     */
    private backtest.engine.data.ValuationLookup valuationFor(String symbol, String startDate, String endDate) {
        if (symbol == null || symbol.isBlank()) return backtest.engine.data.ValuationLookup.empty();
        try {
            LocalDate s = startDate != null ? parseDate(startDate, "startDate") : null;
            LocalDate e = endDate != null ? parseDate(endDate, "endDate") : null;
            return fundamentalDataService.lookupFor(symbol, s, e);
        } catch (Exception ex) {
            return backtest.engine.data.ValuationLookup.empty();
        }
    }

    /**
     * 단일 전략 백테스트(동기) - 시장 데이터 전용.
     * <p>
     * 단일 전략 화면(BacktestPage)에서만 사용하는 가장 단순한 경로:
     * - 비동기(job/progress) 없음
     * - 이벤트 기반 엔진 없음
     * - 디버그 로그 없음
     * - 리스크 엔진 없음
     * - 레짐 필터 없음
     * - 입력 데이터는 시장데이터(symbol 또는 BUILDER 유니버스)만 허용
     */
    public BacktestResponseDto runSingleMarketBacktest(SingleMarketBacktestRequestDto request) {
        if (request == null || request.strategy() == null) {
            throw new IllegalArgumentException("strategy가 필요합니다");
        }

        // 시장데이터만 허용: symbol이 없으면 BUILDER 전략만 허용 (유니버스 해석)
        boolean symbolBlank = request.symbol() == null || request.symbol().isBlank();
        boolean isBuilder = "BUILDER".equalsIgnoreCase(request.strategy().strategyType());
        if (symbolBlank && !isBuilder) {
            throw new IllegalArgumentException("단일 백테스트는 시장 데이터(symbol)가 필요합니다. (BUILDER 전략은 예외)");
        }

        // 이 경로에서는 bars 직접 입력을 허용하지 않는다.
        BacktestRequestDto baseReq = new BacktestRequestDto(
                request.strategy(),
                List.of(),
                request.config(),
                null,
                null,
                false,
                false,
                request.symbol(),
                request.interval(),
                request.interval(),
                request.startDate(),
                request.endDate()
        );

        BacktestRequestDto effectiveRequest = baseReq;
        List<Bar> bars = null;
        BacktestResponseDto.MarketContextDto marketContext = null;
        BacktestResponseDto.VirtualEtfSummaryDto virtualEtfSummary = null;

        // BUILDER 유니버스 해석 (symbol 비어 있을 때만)
        boolean needUniverseResolve = effectiveRequest.symbol() == null || effectiveRequest.symbol().isBlank();
        if ("BUILDER".equalsIgnoreCase(effectiveRequest.strategy().strategyType()) && needUniverseResolve) {
            Object strategyIdObj = effectiveRequest.strategy().params() != null ? effectiveRequest.strategy().params().get("strategyId") : null;
            if (strategyIdObj == null) {
                throw new IllegalArgumentException("BUILDER 전략은 strategyId가 필요합니다");
            }
            if (effectiveRequest.effectiveIntervalOrTimeframe() == null || effectiveRequest.startDate() == null || effectiveRequest.endDate() == null) {
                throw new IllegalArgumentException("BUILDER 전략은 interval/startDate/endDate가 필요합니다");
            }
            String strategyId = strategyIdObj.toString();
            var defOpt = userStrategyService.getById(strategyId);
            if (defOpt.isEmpty()) {
                throw new IllegalArgumentException("전략을 찾을 수 없습니다: " + strategyId);
            }
            var def = defOpt.get();
            LocalDate start = parseDate(effectiveRequest.startDate(), "startDate");
            LocalDate end = parseDate(effectiveRequest.endDate(), "endDate");
            var resolvedResult = def.hasValuationStrategyGroups()
                    ? universeResolverService.resolveWithStrategyGroups(
                    def.universeOrAll(), def.valuationStrategyGroups(), start, end)
                    : universeResolverService.resolve(
                    def.universeOrAll(), def.valuationFilters(), def.valuationCombine(), start, end);
            List<String> resolved = resolvedResult.resolvedSymbols();
            var virtualDef = resolvedResult.virtualEtfDefinition();
            if (virtualDef != null) {
                if (virtualDef.constituents() == null || virtualDef.constituents().isEmpty()) {
                    throw new IllegalArgumentException("Virtual ETF 를 구성할 종목이 없습니다. (constituents=0)");
                }
                Timeframe tf = Timeframe.from(effectiveRequest.effectiveIntervalOrTimeframe());
                if (tf == null) {
                    throw new IllegalArgumentException("지원하지 않는 봉 타입(interval/timeframe): " + effectiveRequest.effectiveIntervalOrTimeframe());
                }
                var barsByTicker = new java.util.HashMap<String, List<Bar>>();
                // 데이터가 없는 미래 구간 요청 방지:
                // - constituent 중 하나라도 end 이후 데이터가 없으면 VirtualEtfSeriesBuilder가 해당 구간을 채우려고 시도할 수 있으며,
                //   (과거 구현에서는 flat bar로 직선이 생겼음)
                // - 여기서는 구성 종목들의 실제 마지막 데이터 시점(actualLastTs) 중 "최소"를 기준으로 end를 클램핑한다.
                LocalDate effectiveEnd = end;
                LocalDate minLastDate = null;
                // 구성종목들의 실제 데이터 소스/모드 추적 (Virtual ETF의 priceMode 판정용)
                boolean anyConstituentSynthetic = false;
                boolean anyConstituentReal = false;
                java.util.Set<String> constituentSources = new java.util.LinkedHashSet<>();
                for (String ticker : virtualDef.constituents()) {
                    var loadResult = marketDataService.load(ticker, tf, start, end);
                    if (loadResult.bars() != null && !loadResult.bars().isEmpty()) {
                        barsByTicker.put(ticker, loadResult.bars());
                        if (loadResult.priceMode() == backtest.service.data.CandlePriceMode.SYNTHETIC) {
                            anyConstituentSynthetic = true;
                        } else {
                            anyConstituentReal = true;
                        }
                        if (loadResult.dataSource() != null) {
                            constituentSources.add(loadResult.dataSource());
                        }
                    }
                    if (loadResult.actualLastTs() != null) {
                        LocalDate last = loadResult.actualLastTs().toLocalDate();
                        if (minLastDate == null || last.isBefore(minLastDate)) minLastDate = last;
                    }
                }
                if (minLastDate != null && effectiveEnd.isAfter(minLastDate)) {
                    effectiveEnd = minLastDate;
                }
                // end가 클램핑되면 다시 로드해서 구간을 맞춘다 (barsByTicker 재구성)
                if (!effectiveEnd.equals(end)) {
                    barsByTicker.clear();
                    for (String ticker : virtualDef.constituents()) {
                        var loadResult = marketDataService.load(ticker, tf, start, effectiveEnd);
                        if (loadResult.bars() != null && !loadResult.bars().isEmpty()) {
                            barsByTicker.put(ticker, loadResult.bars());
                        }
                    }
                }
                bars = VirtualEtfSeriesBuilder.build(barsByTicker, virtualDef.constituents(), virtualDef.basePrice());
                if (bars == null || bars.isEmpty()) {
                    throw new IllegalArgumentException(
                            "Virtual ETF 구성 종목 데이터를 불러올 수 없거나 기간 내 교집합이 없습니다. 기간 또는 종목을 확인하세요.");
                }
                if (bars.size() >= MarketDataService.MAX_BARS) {
                    bars = bars.subList(0, MarketDataService.MAX_BARS);
                }
                String displayName = virtualDef.displayName() != null ? virtualDef.displayName() : "Virtual ETF";
                Double lastClose = bars.get(bars.size() - 1).close();
                // Virtual ETF priceMode:
                //  - 모든 구성종목이 실제 시장 데이터(RAW 등)면 → composite-from-real (실 데이터 기반 합성)
                //  - 구성종목 중 하나라도 SYNTHETIC이면 → synthetic (가짜 데이터 경고)
                String virtualPriceMode = (anyConstituentReal && !anyConstituentSynthetic)
                        ? backtest.service.data.CandlePriceMode.COMPOSITE_FROM_REAL.displayName()
                        : backtest.service.data.CandlePriceMode.SYNTHETIC.displayName();
                String virtualDataSource = constituentSources.isEmpty()
                        ? "virtual-etf"
                        : "virtual-etf (" + String.join("+", constituentSources) + ")";
                marketContext = new BacktestResponseDto.MarketContextDto(
                        displayName,
                        tf.name(),
                        effectiveRequest.startDate(),
                        effectiveEnd.toString(),
                        bars.size(),
                        virtualDataSource,
                        null,
                        bars.get(0).timestamp().toString(),
                        bars.get(bars.size() - 1).timestamp().toString(),
                        virtualPriceMode,
                        lastClose
                );
                virtualEtfSummary = new BacktestResponseDto.VirtualEtfSummaryDto(
                        virtualDef.sector(),
                        virtualDef.industry(),
                        virtualDef.marketCapGroup(),
                        virtualDef.constituents(),
                        virtualDef.displayName(),
                        virtualDef.basePrice(),
                        virtualDef.weighting(),
                        virtualDef.sourceType(),
                        virtualDef.constituentCount(),
                        virtualDef.asOfDate(),
                        virtualDef.selectionSummary(),
                        virtualDef.selectionBreakdown()
                );
            } else if (resolved.size() == 1) {
                effectiveRequest = new BacktestRequestDto(
                        effectiveRequest.strategy(), List.of(), effectiveRequest.config(),
                        null, null, false, false,
                        resolved.get(0), effectiveRequest.interval(), effectiveRequest.timeframe(), effectiveRequest.startDate(), effectiveRequest.endDate());
            } else {
                if (resolved.isEmpty()) {
                    throw new IllegalArgumentException("유니버스 조건에 해당하는 종목이 없습니다. 전략의 유니버스/기업가치 조건을 확인하세요.");
                }
                String tfOrInterval = effectiveRequest.effectiveIntervalOrTimeframe();
                if (tfOrInterval == null || tfOrInterval.isBlank()) tfOrInterval = "1d";
                MultiSymbolBacktestRequestDto multiReq = new MultiSymbolBacktestRequestDto(
                        resolved, tfOrInterval, effectiveRequest.startDate(), effectiveRequest.endDate(),
                        effectiveRequest.strategy(), effectiveRequest.config(), null, null);
                MultiSymbolBacktestResponseDto multiRes = runMultiSymbolBacktest(multiReq);
                return aggregateMultiResult(multiRes, effectiveRequest.strategy().strategyType());
            }
        }

        // 시장 데이터 로드 (symbol 또는 virtual ETF bars)
        if (bars == null) {
            if (!effectiveRequest.useMarketData()) {
                throw new IllegalArgumentException("단일 백테스트는 시장 데이터(symbol+기간) 또는 BUILDER 유니버스가 필요합니다");
            }
            String tfOrInterval = effectiveRequest.effectiveIntervalOrTimeframe();
            Timeframe tf = Timeframe.from(tfOrInterval);
            if (tf == null) {
                throw new IllegalArgumentException("지원하지 않는 봉 타입(interval/timeframe): " + tfOrInterval);
            }
            LocalDate start = parseDate(effectiveRequest.startDate(), "startDate");
            LocalDate end = parseDate(effectiveRequest.endDate(), "endDate");
            if (!start.isBefore(end) && !start.equals(end)) {
                throw new IllegalArgumentException("startDate는 endDate보다 이전이어야 합니다");
            }
            LocalDate today = LocalDate.now();
            if (end.isAfter(today)) {
                throw new IllegalArgumentException("종료일은 오늘 이후로 설정할 수 없습니다");
            }
            var loadResult = marketDataService.load(effectiveRequest.symbol(), tf, start, end);
            bars = loadResult.bars();
            if (bars.isEmpty()) {
                throw new IllegalArgumentException(
                        "선택한 기간에 데이터가 없습니다: " + effectiveRequest.symbol() + " " + effectiveRequest.startDate() + "~" + effectiveRequest.endDate());
            }
            if (bars.size() >= MarketDataService.MAX_BARS) {
                throw new IllegalArgumentException(
                        "데이터가 너무 많습니다. 기간을 줄이거나 higher timeframe을 선택하세요 (최대 " + MarketDataService.MAX_BARS + " bars)");
            }
            String base = loadResult.dataSource() != null ? loadResult.dataSource() : "market";
            String ds = loadResult.resampled() && loadResult.resampledFromTf() != null
                    ? base + " (resampled from " + loadResult.resampledFromTf() + ")"
                    : base;
            String actualStart = loadResult.actualFirstTs() != null ? loadResult.actualFirstTs().toString() : null;
            String actualEnd = loadResult.actualLastTs() != null ? loadResult.actualLastTs().toString() : null;
            String priceMode = loadResult.priceMode() != null ? loadResult.priceMode().displayName() : "raw";
            Double lastClose = bars.isEmpty() ? null : bars.get(bars.size() - 1).close();
            marketContext = new BacktestResponseDto.MarketContextDto(
                    effectiveRequest.symbol(),
                    tf.name(),
                    effectiveRequest.startDate(),
                    effectiveRequest.endDate(),
                    bars.size(),
                    ds,
                    loadResult.resampledFromTf(),
                    actualStart,
                    actualEnd,
                    priceMode,
                    lastClose
            );
        }

        BacktestConfig config = toConfig(effectiveRequest.config());
        IndicatorService indicatorService = new IndicatorService();
        Strategy strategy = StrategyFactory.create(
                effectiveRequest.strategy().strategyType(),
                effectiveRequest.strategy().params(),
                userStrategyService
        );

        BacktestEngine engine = new BacktestEngine(config)
                .withValuationLookup(valuationFor(effectiveRequest.symbol(),
                        effectiveRequest.startDate(), effectiveRequest.endDate()));
        BacktestResult result = engine.run(strategy, bars, indicatorService, null, null, null);

        AppliedOptions applied = AppliedOptions.of(false, false, false, false, false, "market");
        return toResponse(strategy.name(), result, applied, null, RiskSummaryDto.empty(), RegimeSummaryDto.empty(), DebugSummaryDto.empty(), marketContext, virtualEtfSummary);
    }

    /**
     * 단일 전략 백테스트 실행. RiskEngine, RegimeConfig 지원.
     * BUILDER 전략 시 전략의 유니버스 설정으로 종목 확정 후 실행.
     * 데이터: bars 직접 전달 또는 symbol+timeframe+startDate+endDate(시장데이터)
     */
    public BacktestResponseDto runBacktest(BacktestRequestDto request) {
        BacktestRequestDto effectiveRequest = request;
        List<Bar> bars = null;
        BacktestResponseDto.MarketContextDto marketContext = null;
        BacktestResponseDto.VirtualEtfSummaryDto virtualEtfSummary = null;

        // BUILDER 유니버스 해석 (symbol 비어 있을 때만)
        boolean needUniverseResolve = request.symbol() == null || request.symbol().isBlank();
        if ("BUILDER".equalsIgnoreCase(request.strategy().strategyType()) && needUniverseResolve) {
            Object strategyIdObj = request.strategy().params() != null ? request.strategy().params().get("strategyId") : null;
            if (strategyIdObj != null && request.effectiveIntervalOrTimeframe() != null && request.startDate() != null && request.endDate() != null) {
                String strategyId = strategyIdObj.toString();
                var defOpt = userStrategyService.getById(strategyId);
                if (defOpt.isPresent()) {
                    var def = defOpt.get();
                    LocalDate start = parseDate(request.startDate(), "startDate");
                    LocalDate end = parseDate(request.endDate(), "endDate");
                    var resolvedResult = def.hasValuationStrategyGroups()
                            ? universeResolverService.resolveWithStrategyGroups(
                                    def.universeOrAll(), def.valuationStrategyGroups(), start, end)
                            : universeResolverService.resolve(
                                    def.universeOrAll(), def.valuationFilters(), def.valuationCombine(), start, end);
                    List<String> resolved = resolvedResult.resolvedSymbols();
                    var virtualDef = resolvedResult.virtualEtfDefinition();
                    if (virtualDef != null) {
                        // Virtual ETF 경로에서는 preview/resolver 규칙에 따라 constituents>=1이면 실행,
                        // 0이면 resolver 단계에서 명확한 오류가 발생해야 한다.
                        if (virtualDef.constituents() == null || virtualDef.constituents().isEmpty()) {
                            throw new IllegalArgumentException("Virtual ETF 를 구성할 종목이 없습니다. (constituents=0)");
                        }
                        Timeframe tf = Timeframe.from(request.effectiveIntervalOrTimeframe());
                        if (tf == null) {
                            throw new IllegalArgumentException("지원하지 않는 봉 타입(interval/timeframe): " + request.effectiveIntervalOrTimeframe());
                        }
                        var barsByTicker = new java.util.HashMap<String, List<Bar>>();
                        boolean anyConstituentSynthetic = false;
                        boolean anyConstituentReal = false;
                        java.util.Set<String> constituentSources = new java.util.LinkedHashSet<>();
                        for (String ticker : virtualDef.constituents()) {
                            var loadResult = marketDataService.load(ticker, tf, start, end);
                            if (loadResult.bars() != null && !loadResult.bars().isEmpty()) {
                                barsByTicker.put(ticker, loadResult.bars());
                                if (loadResult.priceMode() == backtest.service.data.CandlePriceMode.SYNTHETIC) {
                                    anyConstituentSynthetic = true;
                                } else {
                                    anyConstituentReal = true;
                                }
                                if (loadResult.dataSource() != null) {
                                    constituentSources.add(loadResult.dataSource());
                                }
                            }
                        }
                        bars = VirtualEtfSeriesBuilder.build(barsByTicker, virtualDef.constituents(), virtualDef.basePrice());
                        if (bars == null || bars.isEmpty()) {
                            throw new IllegalArgumentException(
                                    "Virtual ETF 구성 종목 데이터를 불러올 수 없거나 기간 내 교집합이 없습니다. 기간 또는 종목을 확인하세요.");
                        }
                        if (bars.size() >= MarketDataService.MAX_BARS) {
                            bars = bars.subList(0, MarketDataService.MAX_BARS);
                        }
                        String displayName = virtualDef.displayName() != null ? virtualDef.displayName() : "Virtual ETF";
                        Double lastClose = bars.get(bars.size() - 1).close();
                        String virtualPriceMode = (anyConstituentReal && !anyConstituentSynthetic)
                                ? backtest.service.data.CandlePriceMode.COMPOSITE_FROM_REAL.displayName()
                                : backtest.service.data.CandlePriceMode.SYNTHETIC.displayName();
                        String virtualDataSource = constituentSources.isEmpty()
                                ? "virtual-etf"
                                : "virtual-etf (" + String.join("+", constituentSources) + ")";
                        marketContext = new BacktestResponseDto.MarketContextDto(
                                displayName,
                                tf.name(),
                                request.startDate(),
                                request.endDate(),
                                bars.size(),
                                virtualDataSource,
                                null,
                                bars.get(0).timestamp().toString(),
                                bars.get(bars.size() - 1).timestamp().toString(),
                                virtualPriceMode,
                                lastClose
                        );
                        virtualEtfSummary = new BacktestResponseDto.VirtualEtfSummaryDto(
                                virtualDef.sector(),
                                virtualDef.industry(),
                                virtualDef.marketCapGroup(),
                                virtualDef.constituents(),
                                virtualDef.displayName(),
                                virtualDef.basePrice(),
                                virtualDef.weighting(),
                                virtualDef.sourceType(),
                                virtualDef.constituentCount(),
                                virtualDef.asOfDate(),
                                virtualDef.selectionSummary(),
                                virtualDef.selectionBreakdown()
                        );
                    } else if (resolved.size() == 1) {
                        effectiveRequest = new BacktestRequestDto(
                                request.strategy(), request.bars(), request.config(),
                                request.riskConfig(), request.regimeConfig(),
                                request.eventDrivenMode(), request.includeDebugLog(),
                                resolved.get(0), request.interval(), request.timeframe(), request.startDate(), request.endDate());
                    } else {
                        if (resolved.isEmpty()) {
                            throw new IllegalArgumentException("유니버스 조건에 해당하는 종목이 없습니다. 전략의 유니버스/기업가치 조건을 확인하세요.");
                        }
                        // 단일 백테스트(BUILDER) 경로에서도 interval/timeframe null-safe 처리 필요
                        // - 프론트는 interval 중심(예: 1d)
                        // - 기존 multi-symbol API는 timeframe 중심이므로, effective 값을 전달한다.
                        String tfOrInterval = request.effectiveIntervalOrTimeframe();
                        if (tfOrInterval == null || tfOrInterval.isBlank()) {
                            tfOrInterval = "1d";
                        }
                        MultiSymbolBacktestRequestDto multiReq = new MultiSymbolBacktestRequestDto(
                                resolved, tfOrInterval, request.startDate(), request.endDate(),
                                request.strategy(), request.config(), request.riskConfig(), request.regimeConfig());
                        MultiSymbolBacktestResponseDto multiRes = runMultiSymbolBacktest(multiReq);
                        return aggregateMultiResult(multiRes, request.strategy().strategyType());
                    }
                }
            }
        }

        if (!effectiveRequest.hasBars() && !effectiveRequest.useMarketData() && !effectiveRequest.useBuilderUniverse() && bars == null) {
            throw new IllegalArgumentException("bars, 시장 데이터(symbol+기간), 또는 BUILDER 전략(기간)이 필요합니다");
        }

        if (bars == null) {
            if (effectiveRequest.useMarketData()) {
            String tfOrInterval = effectiveRequest.effectiveIntervalOrTimeframe();
            Timeframe tf = Timeframe.from(tfOrInterval);
            if (tf == null) {
                throw new IllegalArgumentException("지원하지 않는 봉 타입(interval/timeframe): " + tfOrInterval);
            }
            LocalDate start = parseDate(effectiveRequest.startDate(), "startDate");
            LocalDate end = parseDate(effectiveRequest.endDate(), "endDate");
            if (!start.isBefore(end) && !start.equals(end)) {
                throw new IllegalArgumentException("startDate는 endDate보다 이전이어야 합니다");
            }
            LocalDate today = LocalDate.now();
            if (end.isAfter(today)) {
                throw new IllegalArgumentException("종료일은 오늘 이후로 설정할 수 없습니다");
            }
            var loadResult = marketDataService.load(effectiveRequest.symbol(), tf, start, end);
            bars = loadResult.bars();
            if (bars.isEmpty()) {
                throw new IllegalArgumentException(
                        "선택한 기간에 데이터가 없습니다: " + effectiveRequest.symbol() + " " + effectiveRequest.startDate() + "~" + effectiveRequest.endDate());
            }
            if (bars.size() >= MarketDataService.MAX_BARS) {
                throw new IllegalArgumentException(
                        "데이터가 너무 많습니다. 기간을 줄이거나 higher timeframe을 선택하세요 (최대 " + MarketDataService.MAX_BARS + " bars)");
            }
            String base = loadResult.dataSource() != null ? loadResult.dataSource() : "market";
            String ds = loadResult.resampled() && loadResult.resampledFromTf() != null
                    ? base + " (resampled from " + loadResult.resampledFromTf() + ")"
                    : base;
            String actualStart = loadResult.actualFirstTs() != null ? loadResult.actualFirstTs().toString() : null;
            String actualEnd = loadResult.actualLastTs() != null ? loadResult.actualLastTs().toString() : null;
            String priceMode = loadResult.priceMode() != null ? loadResult.priceMode().displayName() : "raw";
            Double lastClose = bars.isEmpty() ? null : bars.get(bars.size() - 1).close();
            marketContext = new BacktestResponseDto.MarketContextDto(
                    effectiveRequest.symbol(),
                    tf.name(),
                    effectiveRequest.startDate(),
                    effectiveRequest.endDate(),
                    bars.size(),
                    ds,
                    loadResult.resampledFromTf(),
                    actualStart,
                    actualEnd,
                    priceMode,
                    lastClose
            );
            } else {
                bars = toBars(effectiveRequest.bars());
            }
        }
        BacktestConfig config = toConfig(effectiveRequest.config());
        IndicatorService indicatorService = new IndicatorService();

        Strategy strategy = StrategyFactory.create(
                effectiveRequest.strategy().strategyType(),
                effectiveRequest.strategy().params(),
                userStrategyService
        );

        if (effectiveRequest.regimeConfig() != null && Boolean.TRUE.equals(effectiveRequest.regimeConfig().enabled())) {
            strategy = buildRegimeAwareStrategy(effectiveRequest, strategy, indicatorService);
        }

        RiskEngine riskEngine = RiskEngineBuilder.build(effectiveRequest.riskConfig());

        BacktestEngine engine = new BacktestEngine(config)
                .withValuationLookup(valuationFor(effectiveRequest.symbol(),
                        effectiveRequest.startDate(), effectiveRequest.endDate()));
        BacktestResult result = engine.run(strategy, bars, indicatorService, null, null, riskEngine);

        String dataSource = marketContext != null ? "market" : "bars";
        AppliedOptions applied = AppliedOptions.of(false, false, false,
                effectiveRequest.riskConfig() != null, effectiveRequest.regimeConfig() != null && Boolean.TRUE.equals(effectiveRequest.regimeConfig().enabled()),
                dataSource);
        ValidationSummaryDto validationSummary = effectiveRequest.hasBars()
                ? ValidationSummaryDto.from(BarValidator.validate(effectiveRequest.bars()))
                : null;
        return toResponse(strategy.name(), result, applied, validationSummary, RiskSummaryDto.empty(), RegimeSummaryDto.empty(), DebugSummaryDto.empty(), marketContext, virtualEtfSummary);
    }

    /** 멀티 종목 결과를 단일 응답처럼 집계 (평균 수익률, 합산 거래 등). */
    private BacktestResponseDto aggregateMultiResult(MultiSymbolBacktestResponseDto multiRes, String strategyType) {
        if (multiRes.results() == null || multiRes.results().isEmpty()) {
            throw new IllegalArgumentException("멀티 종목 결과가 비어 있습니다.");
        }
        List<BacktestResponseDto> list = multiRes.results();
        double avgReturn = list.stream().mapToDouble(BacktestResponseDto::totalReturn).average().orElse(0);
        double avgWinRate = list.stream().mapToDouble(BacktestResponseDto::winRate).average().orElse(0);
        double avgMdd = list.stream().mapToDouble(BacktestResponseDto::maxDrawdown).average().orElse(0);
        double avgSharpe = list.stream().filter(r -> Double.isFinite(r.sharpeRatio())).mapToDouble(BacktestResponseDto::sharpeRatio).average().orElse(0);
        int totalTrades = list.stream().mapToInt(BacktestResponseDto::tradeCount).sum();
        List<Double> equityCurve = list.get(0).equityCurve() != null ? list.get(0).equityCurve() : List.of();
        return new BacktestResponseDto(
                strategyType + " (유니버스 " + list.size() + "종목)",
                avgReturn, avgWinRate, avgMdd, avgSharpe, totalTrades,
                equityCurve,
                null, list.get(0).trades() != null ? list.get(0).trades() : List.of(),
                null, null, null, null, null,
                new BacktestResponseDto.MarketContextDto(
                        "multi", "", "", "", 0, "universe", null, null, null, null, null),
                list.get(0).candleSeries(), list.get(0).tradeMarkers(),
                null, null, null, null, null, null, null, null
        );
    }

    private Strategy buildRegimeAwareStrategy(BacktestRequestDto request, Strategy fallback,
                                               IndicatorService indicatorService) {
        RegimeConfigDto rc = request.regimeConfig();
        Strategy trend = rc.trendStrategyType() != null
                ? StrategyFactory.create(rc.trendStrategyType(), rc.trendParams() != null ? rc.trendParams() : Map.of())
                : fallback;
        Strategy mr = rc.meanReversionStrategyType() != null
                ? StrategyFactory.create(rc.meanReversionStrategyType(), rc.meanReversionParams() != null ? rc.meanReversionParams() : Map.of())
                : fallback;
        RegimeDetector detector = CompositeRegimeDetector.builder()
                .maPeriod(rc.maPeriod() != null ? rc.maPeriod() : 20)
                .volatilityThreshold(rc.volatilityThreshold() != null ? rc.volatilityThreshold() : 0.03)
                .useBenchmark(false)
                .useBreadth(false)
                .build();
        StrategySelector selector = StrategySelector.defaultMapping(trend, mr, null, fallback);
        RegimeDetectorInput input = new RegimeDetectorInput(null, 1.0, new IndicatorServiceAdapter(indicatorService));
        return StrategySelector.wrap(detector, selector, input, fallback);
    }

    /**
     * 이벤트 기반 백테스트 실행. 디버그 로그 수집 optional.
     * EventDrivenBacktestEngine 사용, RiskEngine 미지원.
     */
    public EventDrivenBacktestResponseDto runEventDrivenBacktest(EventDrivenBacktestRequestDto request) {
        BacktestRequestDto req = request.request();
        if (!req.hasBars() && !req.useMarketData()) {
            throw new IllegalArgumentException("bars 또는 (symbol, timeframe, startDate, endDate)가 필요합니다");
        }
        List<Bar> bars;
        BacktestResponseDto.MarketContextDto marketContext = null;
        if (req.useMarketData()) {
            String tfOrInterval = req.effectiveIntervalOrTimeframe();
            if (tfOrInterval == null || tfOrInterval.isBlank()) tfOrInterval = "1d";
            Timeframe tf = Timeframe.from(tfOrInterval);
            if (tf == null) throw new IllegalArgumentException("지원하지 않는 봉 타입(interval/timeframe): " + tfOrInterval);
            LocalDate start = parseDate(req.startDate(), "startDate");
            LocalDate end = parseDate(req.endDate(), "endDate");
            if (!start.isBefore(end) && !start.equals(end)) {
                throw new IllegalArgumentException("startDate는 endDate보다 이전이어야 합니다");
            }
            var loadResult = marketDataService.load(req.symbol(), tf, start, end);
            bars = loadResult.bars();
            if (bars.isEmpty()) {
                throw new IllegalArgumentException("선택한 기간에 데이터가 없습니다: " + req.symbol() + " " + req.startDate() + "~" + req.endDate());
            }
            if (bars.size() >= MarketDataService.MAX_BARS) {
                throw new IllegalArgumentException("데이터가 너무 많습니다 (최대 " + MarketDataService.MAX_BARS + " bars)");
            }
            String base = loadResult.dataSource() != null ? loadResult.dataSource() : "market";
            String ds = loadResult.resampled() && loadResult.resampledFromTf() != null
                    ? base + " (resampled from " + loadResult.resampledFromTf() + ")" : base;
            String actualStart = loadResult.actualFirstTs() != null ? loadResult.actualFirstTs().toString() : null;
            String actualEnd = loadResult.actualLastTs() != null ? loadResult.actualLastTs().toString() : null;
            String priceMode = loadResult.priceMode() != null ? loadResult.priceMode().displayName() : "raw";
            Double lastClose = bars.isEmpty() ? null : bars.get(bars.size() - 1).close();
            marketContext = new BacktestResponseDto.MarketContextDto(
                    req.symbol(), tf.name(), req.startDate(), req.endDate(), bars.size(), ds, loadResult.resampledFromTf(),
                    actualStart, actualEnd, priceMode, lastClose);
        } else {
            bars = toBars(req.bars());
        }
        BacktestConfig config = toConfig(req.config());
        IndicatorService indicatorService = new IndicatorService();

        Strategy strategy = StrategyFactory.create(
                req.strategy().strategyType(),
                req.strategy().params(),
                userStrategyService
        );

        if (req.regimeConfig() != null && Boolean.TRUE.equals(req.regimeConfig().enabled())) {
            strategy = buildRegimeAwareStrategy(req, strategy, indicatorService);
        }

        EventBus eventBus = new EventBus();
        BacktestLogCollector logCollector = null;
        if (request.includeDebugLog()) {
            logCollector = new BacktestLogCollector(strategy.name());
            logCollector.attach(eventBus);
        }

        EventDrivenBacktestEngine engine = new EventDrivenBacktestEngine(config, eventBus);
        BacktestResult result = engine.run(strategy, bars, indicatorService);

        Map<String, Object> debugLog = logCollector != null
                ? LogExporter.toResponseMap(logCollector.getLog())
                : null;

        String dataSource = marketContext != null ? "market" : "bars";
        AppliedOptions applied = AppliedOptions.of(false, true, request.includeDebugLog(),
                false, req.regimeConfig() != null && Boolean.TRUE.equals(req.regimeConfig().enabled()),
                dataSource);
        ValidationSummaryDto validationSummary = req.hasBars()
                ? ValidationSummaryDto.from(BarValidator.validate(req.bars()))
                : null;
        DebugSummaryDto debugSummary = logCollector != null
                ? buildDebugSummary(logCollector.getLog())
                : DebugSummaryDto.empty();
        BacktestResponseDto resp = toResponse(strategy.name(), result, applied, validationSummary, RiskSummaryDto.empty(), RegimeSummaryDto.empty(), debugSummary, marketContext, null);
        return new EventDrivenBacktestResponseDto(resp, debugLog);
    }

    /**
     * 여러 전략 비교 실행. 전략별 전체 BacktestResponseDto 반환.
     * <p>
     * 동작:
     *  - BUILDER 전략: 자체 universe(저장된 종목/Virtual ETF)로 독립 실행 → symbol 입력 불필요
     *  - BUILTIN 전략(MA_CROSSOVER 등): request.symbol()로 실행 (공통 비교 기준 종목)
     *  - bars가 직접 제공되면 모든 전략에 동일 bars 적용 (하위호환)
     */
    public BacktestCompareResponseDto runCompare(BacktestCompareRequestDto request) {
        if (request.strategies() == null || request.strategies().isEmpty()) {
            throw new IllegalArgumentException("strategies는 비어있을 수 없습니다");
        }

        boolean allBuilder = request.strategies().stream()
                .allMatch(s -> "BUILDER".equalsIgnoreCase(s.strategyType()));

        // 모든 전략이 BUILDER가 아니고 시장 데이터/bars도 없으면 에러
        if (!allBuilder && !request.hasBars() && !request.useMarketData()) {
            throw new IllegalArgumentException("BUILTIN 전략을 비교하려면 (symbol, timeframe, startDate, endDate) 또는 bars가 필요합니다");
        }

        // bars 직접 입력 → 기존 로직 유지 (모든 전략에 동일 bars 적용)
        if (request.hasBars()) {
            return runCompareWithBars(request);
        }

        // 각 전략을 독립적으로 실행 (BUILDER는 자체 universe, BUILTIN은 공통 symbol)
        List<BacktestResponseDto> dtos = new ArrayList<>();
        for (StrategyParamsDto stratDto : request.strategies()) {
            try {
                boolean isBuilder = "BUILDER".equalsIgnoreCase(stratDto.strategyType());
                String effectiveSymbol = isBuilder ? null : request.symbol();
                BacktestRequestDto perStrategyReq = new BacktestRequestDto(
                        stratDto,
                        List.of(),
                        request.config(),
                        null,
                        null,
                        false,
                        false,
                        effectiveSymbol,
                        request.timeframe(),
                        request.timeframe(),
                        request.startDate(),
                        request.endDate()
                );
                // runBacktest가 BUILDER 유니버스/symbol 분기를 모두 처리
                BacktestResponseDto resp = runBacktest(perStrategyReq);
                dtos.add(resp);
            } catch (Exception e) {
                String name = stratDto.strategyType() + (stratDto.params() != null && stratDto.params().get("strategyId") != null
                        ? " (" + stratDto.params().get("strategyId") + ")" : "");
                dtos.add(toErrorResult(name, e.getMessage()));
            }
        }
        return new BacktestCompareResponseDto(dtos);
    }

    /** bars 직접 입력 시: 모든 전략에 동일 bars 적용 (기존 동작 유지) */
    private BacktestCompareResponseDto runCompareWithBars(BacktestCompareRequestDto request) {
        List<Bar> bars = toBars(request.bars());
        BacktestConfig config = toConfig(request.config());

        List<Strategy> strategies = request.strategies().stream()
                .map(s -> StrategyFactory.create(s.strategyType(), s.params(), userStrategyService))
                .toList();

        StrategyComparisonService comparisonService = new StrategyComparisonService(config);
        List<backtest.service.CompareResult> results = comparisonService.compare(strategies, bars);

        List<BacktestResponseDto> dtos = results.stream()
                .map(cr -> toResponse(cr.strategyName(), cr.result(), null, null, null, null, null, null, null))
                .collect(Collectors.toList());
        return new BacktestCompareResponseDto(dtos);
    }

    private List<Bar> toBars(List<BarDto> dtos) {
        return dtos.stream()
                .map(b -> new Bar(b.timestamp(), b.open(), b.high(), b.low(), b.close(), b.volume()))
                .toList();
    }

    private BacktestConfig toConfig(BacktestConfigDto dto) {
        if (dto == null) return BacktestConfig.conservative();
        double taxRate = dto.taxPercent() != null ? dto.taxPercent() / 100.0 : 0.0;
        int warmup = dto.warmupBars() != null && dto.warmupBars() >= 0 ? dto.warmupBars() : 0;
        return new BacktestConfig(
                dto.initialCapital(), dto.feeRate(), dto.slippageRate(), taxRate,
                dto.leverage(), dto.maintenanceMarginRate(), dto.liquidationMarginLevel(),
                dto.borrowFeeRateAnnual(), 0.02, warmup, dto.positionSizingMode(), dto.positionSizeValue(),
                backtest.engine.bias.BiasPreventionConfig.conservative(), null, null);
    }

    /**
     * 멀티 종목 백테스트: 동일 전략을 여러 종목에 적용.
     */
    public MultiSymbolBacktestResponseDto runMultiSymbolBacktest(MultiSymbolBacktestRequestDto request) {
        String tfOrInterval = request.timeframe();
        if (tfOrInterval == null || tfOrInterval.isBlank()) tfOrInterval = "1d";
        Timeframe tf = Timeframe.from(tfOrInterval);
        if (tf == null) throw new IllegalArgumentException("지원하지 않는 봉 타입(interval/timeframe): " + tfOrInterval);
        LocalDate start = parseDate(request.startDate(), "startDate");
        LocalDate end = parseDate(request.endDate(), "endDate");
        if (!start.isBefore(end) && !start.equals(end)) {
            throw new IllegalArgumentException("startDate는 endDate보다 이전이어야 합니다");
        }

        List<BacktestResponseDto> results = new ArrayList<>();
        for (String symbol : request.symbols()) {
            BacktestRequestDto req = new BacktestRequestDto(
                    request.strategy(),
                    List.of(),
                    request.config(),
                    request.riskConfig(),
                    request.regimeConfig(),
                    null,
                    null,
                    symbol.trim(),
                    request.timeframe(),
                    request.timeframe(),
                    request.startDate(),
                    request.endDate()
            );
            try {
                results.add(runBacktest(req));
            } catch (Exception e) {
                results.add(toErrorResult(symbol, e.getMessage()));
            }
        }
        return new MultiSymbolBacktestResponseDto(results);
    }

    private static final int MAX_CHART_CANDLES = 2_000;
    private static final int MAX_TRADE_MARKERS = 500;

    private BacktestResponseDto toErrorResult(String symbol, String error) {
        return new BacktestResponseDto(
                symbol + " (오류: " + error + ")",
                0, 0, 0, 0, 0,
                List.of(),
                null, List.of(),
                null, null, null, null, null,
                new BacktestResponseDto.MarketContextDto(symbol, "", "", "", 0, "error", null, null, null, null, null),
                List.of(), List.of(),
                null, null, null, null, null, null, null, null
        );
    }

    /** Compare Job 등에서 BacktestResult → DTO 변환용. */
    public BacktestResponseDto runBacktestFromResult(String strategyName, BacktestResult result) {
        return toResponse(strategyName, result, null, null, RiskSummaryDto.empty(), RegimeSummaryDto.empty(), DebugSummaryDto.empty(), null, null);
    }

    private DebugSummaryDto buildDebugSummary(backtest.engine.log.BacktestDebugLog log) {
        int signals = log.signalLogs() != null ? log.signalLogs().size() : 0;
        int decisions = log.decisionTraces() != null ? log.decisionTraces().size() : 0;
        int executions = log.executionTraces() != null ? log.executionTraces().size() : 0;
        int total = signals + decisions + executions
                + (log.positionSizeCalcLogs() != null ? log.positionSizeCalcLogs().size() : 0)
                + (log.orderRejectionLogs() != null ? log.orderRejectionLogs().size() : 0)
                + (log.assetChangeLogs() != null ? log.assetChangeLogs().size() : 0)
                + (log.tradeLogs() != null ? log.tradeLogs().size() : 0);
        return new DebugSummaryDto(total, false, Map.of(
                "signal", signals, "decision", decisions, "execution", executions));
    }

    private BacktestResponseDto toResponse(String strategyName, BacktestResult result,
                                           AppliedOptions appliedOptions,
                                           ValidationSummaryDto validationSummary,
                                           RiskSummaryDto riskSummary,
                                           RegimeSummaryDto regimeSummary,
                                           DebugSummaryDto debugSummary,
                                           BacktestResponseDto.MarketContextDto marketContext,
                                           BacktestResponseDto.VirtualEtfSummaryDto virtualEtfSummary) {
        var m = result.metrics();
        var ext = new BacktestResponseDto.ExtendedMetricsDto(
                m.cagrPct(), m.sortinoRatio(), m.calmarRatio(), m.expectancy(),
                m.averageWin(), m.averageLoss(), m.averageWinPct(), m.averageLossPct(), m.payoffRatio(), m.recoveryFactor(),
                m.exposurePct(), m.avgHoldingPeriodDays(),
                m.monthlyReturns(), m.yearlyReturns()
        );
        List<TradeDto> trades = result.trades().stream()
                .map(this::toTradeDto)
                .collect(Collectors.toList());

        List<TradeLogDto> tradeLogs = buildTradeLogs(result.trades(), result.exitMetas());
        List<EquityPointDto> equityCurvePoints = buildEquityCurvePoints(result.equityCurve(), result.barsOpt().orElse(null));
        List<DrawdownPointDto> drawdownCurve = buildDrawdownCurve(result.equityCurve(), result.barsOpt().orElse(null));
        List<String> diagWarnings = buildDiagnosticsWarnings(result, result.barsOpt().orElse(null));
        List<RejectedEntryDto> recentRejected = result.rejectedEntryAttempts().stream()
                .filter(r -> !r.isAccepted())
                .limit(20)
                .map(r -> new RejectedEntryDto(
                        r.timestamp() != null ? r.timestamp().toString() : null,
                        r.rawFillPrice(), r.availableCash(), r.positionSizingMode(), r.positionSizeValue(),
                        r.calculatedQuantity(), r.estimatedGrossCost(), r.estimatedCommission(), r.estimatedTotalCost(),
                        r.rejectedReason(), r.explanation()))
                .collect(Collectors.toList());
        BacktestDiagnosticsDto diagnostics = new BacktestDiagnosticsDto(
                result.rawEntrySignalCount(),
                result.rawExitSignalCount(),
                result.signalCountEntry(),
                result.signalCountExit(),
                result.skippedSignalsByWarmup(),
                result.skippedSignalsByCapital(),
                "신호는 봉 종가 시점, 체결은 다음 봉 시가 (NEXT_BAR_OPEN). intrabar 손절/익절/트레일링스탑 적용.",
                "동일 봉에서 손절·익절 동시 터치 시 더 불리한 가격(롱 기준 손절) 우선. 리스크 청산 후 exit rule.",
                recentRejected,
                diagWarnings,
                result.config() != null ? Double.valueOf(result.config().initialCapital()) : null,
                result.config() != null ? result.config().positionSizingMode() : null,
                result.config() != null ? result.config().positionSizeValue() : null);

        List<Bar> barsUsed = result.barsOpt().orElse(null);
        String dataRangeActual = (barsUsed != null && !barsUsed.isEmpty())
                ? barsUsed.get(0).timestamp() + " ~ " + barsUsed.get(barsUsed.size() - 1).timestamp()
                : null;

        List<CandleDto> candleSeries = buildCandleSeries(barsUsed);
        List<TradeMarkerDto> tradeMarkers = buildTradeMarkers(result.trades());

        return new BacktestResponseDto(
                strategyName,
                m.totalReturnPct(),
                m.winRatePct(),
                m.maxDrawdownPct(),
                m.sharpeRatio(),
                m.totalTrades(),
                result.equityCurve(),
                ext,
                trades,
                appliedOptions,
                validationSummary,
                riskSummary,
                regimeSummary,
                debugSummary,
                marketContext,
                candleSeries,
                tradeMarkers,
                tradeLogs,
                equityCurvePoints,
                drawdownCurve,
                diagnostics,
                result.config() != null ? result.config().warmupBars() : null,
                dataRangeActual,
                null,
                virtualEtfSummary
        );
    }

    private List<String> buildDiagnosticsWarnings(BacktestResult result, List<Bar> barsUsed) {
        List<String> warnings = new ArrayList<>();
        int rawEntry = result.rawEntrySignalCount();
        int entryFills = result.signalCountEntry();
        int warmup = result.skippedSignalsByWarmup();
        int capital = result.skippedSignalsByCapital();
        if (rawEntry == 0) {
            warnings.add("진입 신호가 한 번도 발생하지 않았습니다. 전략 진입 조건(Entry Rule) 또는 기간/지표 warmup을 확인하세요.");
        } else if (entryFills == 0) {
            if (warmup > 0 || capital > 0) {
                warnings.add("진입 신호는 " + rawEntry + "회 발생했으나 체결이 없었습니다. (warmup 스킵: " + warmup + ", 자본/사이징 스킵: " + capital + "). 거부 사유는 결과 하단 '거부된 진입'에서 확인하세요.");
            } else {
                warnings.add("진입 신호는 발생했으나 체결이 없었습니다. (이미 포지션 보유 또는 다음 봉 없음 등)");
            }
        }
        if (result.config() != null && barsUsed != null) {
            int warmupBars = result.config().warmupBars();
            int evaluableBars = Math.max(0, barsUsed.size() - warmupBars - 1);
            if (evaluableBars < 20 && barsUsed.size() >= 20) {
                warnings.add("선택한 기간이 짧아 warmup 이후 평가 구간이 " + evaluableBars + "봉입니다. 기간을 늘리면 신호가 나올 수 있습니다.");
            }
            if (result.config().initialCapital() <= 0) {
                warnings.add("초기 자본이 0 이하입니다. 진입 체결이 불가능합니다.");
            }
        }
        return warnings;
    }

    private List<TradeLogDto> buildTradeLogs(List<Trade> trades, List<ExitMeta> exitMetas) {
        if (trades == null || trades.isEmpty()) return List.of();
        List<TradeLogDto> out = new ArrayList<>();
        for (int i = 0; i < trades.size(); i++) {
            Trade t = trades.get(i);
            ExitMeta meta = (exitMetas != null && i < exitMetas.size()) ? exitMetas.get(i) : null;
            double grossPnl = t.pnl() + t.entryOrder().fee() + t.exitOrder().fee() + t.borrowFee();
            out.add(new TradeLogDto(
                    "T" + (i + 1),
                    t.entryTime().toString(),
                    t.exitTime().toString(),
                    t.entryOrder().executedPrice(),
                    t.exitOrder().executedPrice(),
                    t.quantity(),
                    grossPnl,
                    t.pnl(),
                    t.returnPct(),
                    meta != null ? meta.barsHeld() : 0,
                    meta != null ? meta.mfePct() : null,
                    meta != null ? meta.maePct() : null,
                    meta != null ? meta.exitReason() : ExitMeta.EXIT_RULE,
                    t.side().name()
            ));
        }
        return out;
    }

    private List<EquityPointDto> buildEquityCurvePoints(List<Double> equityCurve, List<Bar> bars) {
        if (equityCurve == null || equityCurve.isEmpty() || bars == null || bars.isEmpty()) return List.of();
        if (equityCurve.size() < 2 || equityCurve.size() != bars.size() + 1) return List.of();
        List<EquityPointDto> out = new ArrayList<>();
        double peak = Math.max(1e-9, equityCurve.get(0));
        for (int i = 0; i < bars.size(); i++) {
            double eq = equityCurve.get(i + 1);
            if (eq > peak && Double.isFinite(eq)) peak = eq;
            double ddPct = peak <= 1e-9 ? 0 : ((peak - eq) / peak) * 100.0;
            out.add(new EquityPointDto(
                    bars.get(i).timestamp().toString(),
                    eq,
                    eq,
                    0,
                    Double.isFinite(ddPct) ? ddPct : 0
            ));
        }
        return out;
    }

    private List<DrawdownPointDto> buildDrawdownCurve(List<Double> equityCurve, List<Bar> bars) {
        if (equityCurve == null || equityCurve.isEmpty() || bars == null || bars.isEmpty()) return List.of();
        if (equityCurve.size() < 2 || equityCurve.size() != bars.size() + 1) return List.of();
        List<DrawdownPointDto> out = new ArrayList<>();
        double peak = Math.max(1e-9, equityCurve.get(0));
        for (int i = 0; i < bars.size(); i++) {
            double eq = equityCurve.get(i + 1);
            if (eq > peak && Double.isFinite(eq)) peak = eq;
            double ddPct = peak <= 1e-9 ? 0 : ((peak - eq) / peak) * 100.0;
            out.add(new DrawdownPointDto(bars.get(i).timestamp().toString(), Double.isFinite(ddPct) ? ddPct : 0));
        }
        return out;
    }

    /**
     * 백테스트에 사용된 bars를 차트용 candleSeries로 변환.
     * first/last 봉 항상 포함, 마지막 close = summary close 일치 보장.
     */
    private List<CandleDto> buildCandleSeries(List<Bar> bars) {
        if (bars == null || bars.isEmpty()) return List.of();
        // 프론트(lightweight-charts)에서 Date 파싱 안정성을 위해
        // LocalDateTime.toString()의 나노초(예: .123456789) 표기를 제거한 형태로 내려준다.
        // (브라우저/런타임에 따라 3자리(ms) 초과 소수부는 Invalid Date로 처리될 수 있음)
        final java.time.format.DateTimeFormatter TS_FMT =
                java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

        // 디버그(요청): 입력/출력 개수 및 기간 확인
        // - candles 배열이 마지막 거래 이후 잘려서 내려오는지 확인하기 위함
        System.out.println("[buildCandleSeries] 입력 bars 수: " + bars.size()
                + " | 시작: " + bars.get(0).timestamp()
                + " | 종료: " + bars.get(bars.size() - 1).timestamp());

        // 중요: 차트 캔들은 백테스트 기간 전체를 그대로 전달한다.
        // (기존 MAX_CHART_CANDLES 기반 downsampling은 특정 구간(예: 마지막 BUY 이후)에 샘플이 거의 없어
        //  캔들이 '사라진 것처럼' 보일 수 있다.)
        List<CandleDto> out = new ArrayList<>(bars.size());
        for (Bar b : bars) {
            if (b == null || b.timestamp() == null) continue;
            out.add(new CandleDto(
                    b.timestamp().format(TS_FMT),
                    b.open(),
                    b.high(),
                    b.low(),
                    b.close(),
                    b.volume()
            ));
        }

        System.out.println("[buildCandleSeries] 출력 candles 수: " + out.size());
        return Collections.unmodifiableList(out);
    }

    private List<TradeMarkerDto> buildTradeMarkers(List<Trade> trades) {
        if (trades == null || trades.isEmpty()) return List.of();
        final java.time.format.DateTimeFormatter TS_FMT =
                java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
        List<TradeMarkerDto> out = new ArrayList<>();
        int limit = MAX_TRADE_MARKERS / 2;
        int count = 0;
        for (int i = 0; i < trades.size() && count < limit; i++) {
            Trade t = trades.get(i);
            String entrySide = t.isLong() ? "BUY" : "SELL";
            String exitSide;
            if (t.isForceClose()) {
                exitSide = "FORCE_CLOSE";
            } else {
                exitSide = t.isLong() ? "SELL" : "BUY";
            }
            out.add(new TradeMarkerDto(
                    t.entryTime().format(TS_FMT),
                    entrySide,
                    t.entryOrder().executedPrice(),
                    t.quantity(),
                    i,
                    "진입 #" + (i + 1)
            ));
            out.add(new TradeMarkerDto(
                    t.exitTime().format(TS_FMT),
                    exitSide,
                    t.exitOrder().executedPrice(),
                    t.quantity(),
                    i,
                    t.isForceClose() ? ("종료청산 #" + (i + 1)) : ("청산 #" + (i + 1))
            ));
            count++;
        }
        return Collections.unmodifiableList(out);
    }

    private LocalDate parseDate(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + "가 필요합니다");
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(fieldName + " 형식이 올바르지 않습니다 (yyyy-MM-dd): " + value);
        }
    }

    private TradeDto toTradeDto(Trade t) {
        long holdingDays = ChronoUnit.DAYS.between(t.entryTime(), t.exitTime());
        boolean force = t.isForceClose();
        String status = force ? "종료청산" : "청산완료";
        return new TradeDto(
                "",
                t.side().name(),
                t.entryTime().toString(),
                t.exitTime().toString(),
                t.entryOrder().executedPrice(),
                t.exitOrder().executedPrice(),
                t.quantity(),
                t.pnl(),
                t.returnPct(),
                t.entryOrder().fee(),
                t.exitOrder().fee(),
                t.borrowFee(),
                holdingDays,
                force,
                status
        );
    }

}
