package backtest.api.service;

import backtest.api.dto.BacktestConfigDto;
import backtest.api.dto.BacktestRequestDto;
import backtest.api.dto.BacktestResponseDto;
import backtest.api.dto.EquityPointDto;
import backtest.api.dto.ModelBacktestRequestDto;
import backtest.api.dto.ModelBacktestResponseDto;
import backtest.api.dto.StrategyParamsDto;
import backtest.api.dto.TradeDto;
import backtest.engine.Bar;
import backtest.engine.data.Timeframe;
import backtest.service.MarketDataService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 4-카테고리 모델 포트폴리오 백테스트.
 * <ul>
 *   <li>주식(equity): STRATEGY는 백테스트 실행 + heldDates / 미보유시 대기현금. SYMBOL은 buy & hold.</li>
 *   <li>채권(bond): 채권 ETF buy & hold (가격은 쿠폰 포함 변동).</li>
 *   <li>대체(alternative): 시장데이터(금/은) buy & hold 또는 사용자 정의 연수익률(부동산).</li>
 *   <li>현금(cash): 통화별 환율(KRW 기준) × (1 + 일별 금리). 원화는 환율=1.</li>
 * </ul>
 * 리밸런싱: 주기마다 카테고리 비중 + 각 holding 비중 모두 목표값으로 복원.
 */
@Service
public class ModelBacktestService {

    private static final Logger log = LoggerFactory.getLogger(ModelBacktestService.class);
    private static final int TRADING_DAYS_PER_YEAR = 252;

    private final BacktestApiService backtestApiService;
    private final MarketDataService marketDataService;

    public ModelBacktestService(BacktestApiService backtestApiService, MarketDataService marketDataService) {
        this.backtestApiService = backtestApiService;
        this.marketDataService = marketDataService;
    }

    public ModelBacktestResponseDto run(ModelBacktestRequestDto req) {
        validate(req);
        List<String> warnings = new ArrayList<>();

        Timeframe tf = Timeframe.from(req.timeframe() != null ? req.timeframe() : "D1");
        if (tf == null) tf = Timeframe.D1;
        LocalDate start = LocalDate.parse(req.startDate());
        LocalDate end = LocalDate.parse(req.endDate());
        double initial = req.initialCapital() > 0 ? req.initialCapital() : 10_000_000;

        // 1. 주식 카테고리: 전략은 백테스트 실행, 종목은 시장 데이터 로드
        Map<String, StrategySeries> strategySeries = new LinkedHashMap<>();
        Map<String, PriceSeries> symbolSeries = new LinkedHashMap<>();
        for (var h : safe(req.equityHoldings())) {
            if ("STRATEGY".equalsIgnoreCase(h.kind())) {
                StrategySeries s = runStrategyBacktest(h, tf, req.startDate(), req.endDate(), initial, warnings);
                if (s != null) strategySeries.put(h.id(), s);
            } else if ("SYMBOL".equalsIgnoreCase(h.kind())) {
                PriceSeries p = loadPriceSeries(h.id(), tf, start, end, warnings);
                if (p != null) symbolSeries.put(h.id(), p);
            }
        }

        // 2. 채권 ETF 가격 시리즈
        Map<String, PriceSeries> bondSeries = new LinkedHashMap<>();
        for (var b : safe(req.bondHoldings())) {
            PriceSeries p = loadPriceSeries(b.symbol(), tf, start, end, warnings);
            if (p != null) bondSeries.put(b.symbol(), p);
        }

        // 3. 대체 자산: 심볼이 있으면 시장데이터, 없으면 customAnnualReturn으로 합성
        Map<String, PriceSeries> alternativeSeries = new LinkedHashMap<>();
        Map<String, Double> alternativeFixedRateById = new HashMap<>();
        for (var a : safe(req.alternativeHoldings())) {
            String key = altKey(a);
            if (a.symbol() != null && !a.symbol().isBlank()) {
                PriceSeries p = loadPriceSeries(a.symbol(), tf, start, end, warnings);
                if (p != null) alternativeSeries.put(key, p);
            } else if (a.customAnnualReturnPct() != null) {
                alternativeFixedRateById.put(key, a.customAnnualReturnPct());
            } else {
                warnings.add("[" + a.displayName() + "] symbol과 customAnnualReturnPct 모두 없음 → 0% 수익률로 처리");
                alternativeFixedRateById.put(key, 0.0);
            }
        }

        // 4. 현금/통화: KRW 외 통화는 환율(KRW=X 등) 시리즈 필요
        Map<String, PriceSeries> fxSeries = new LinkedHashMap<>();
        for (var c : safe(req.cashHoldings())) {
            String fx = fxSymbolFor(c.currency());
            if (fx != null && !fxSeries.containsKey(fx)) {
                PriceSeries p = loadPriceSeries(fx, tf, start, end, warnings);
                if (p != null) fxSeries.put(fx, p);
            }
        }

        // 5. 공통 일자축 만들기 (모든 가격 시리즈 일자의 합집합 정렬)
        TreeMap<LocalDate, Boolean> dateAxisMap = new TreeMap<>();
        for (var s : strategySeries.values()) for (LocalDate d : s.dates) dateAxisMap.put(d, true);
        for (var s : symbolSeries.values()) for (LocalDate d : s.dates) dateAxisMap.put(d, true);
        for (var s : bondSeries.values()) for (LocalDate d : s.dates) dateAxisMap.put(d, true);
        for (var s : alternativeSeries.values()) for (LocalDate d : s.dates) dateAxisMap.put(d, true);
        for (var s : fxSeries.values()) for (LocalDate d : s.dates) dateAxisMap.put(d, true);

        // 시장 데이터가 하나도 없을 때 (예: 현금/부동산만 있는 경우) → 일자축을 영업일 균등 분배
        if (dateAxisMap.isEmpty()) {
            LocalDate cursor = start;
            while (!cursor.isAfter(end)) {
                dateAxisMap.put(cursor, true);
                cursor = cursor.plusDays(7); // 주 단위로 (단순화)
            }
            if (dateAxisMap.isEmpty()) {
                warnings.add("백테스트할 일자축을 만들 수 없습니다.");
                return emptyResponse(req, warnings);
            }
        }
        List<LocalDate> dates = new ArrayList<>(dateAxisMap.keySet());

        // 6. 벤치마크
        List<Double> benchmarkCurve = loadBenchmarkCurve(req.benchmarkSymbol(), tf, dates, initial, warnings);

        // 7. 시뮬레이션
        SimulationResult sim = simulate(
                req, dates,
                strategySeries, symbolSeries, bondSeries,
                alternativeSeries, alternativeFixedRateById, fxSeries,
                initial
        );

        // 8. 메트릭
        var metrics = computeMetrics(sim.equity, benchmarkCurve, dates);

        // 9. holding 시리즈 + 리밸런싱 주기 계산
        List<ModelBacktestResponseDto.HoldingSeriesDto> holdingsOverTime = buildHoldingsOverTime(sim, dates, req);
        List<ModelBacktestResponseDto.RebalancePeriodDto> periods = buildRebalancePeriods(sim, dates);

        // 10. 응답
        List<String> tsStr = dates.stream().map(LocalDate::toString).toList();
        return new ModelBacktestResponseDto(
                req.modelName() != null ? req.modelName() : "Model",
                tsStr,
                sim.equity,
                benchmarkCurve,
                sim.snapshots,
                buildFinalAllocation(sim),
                metrics,
                sim.rebalanceEvents,
                holdingsOverTime,
                periods,
                warnings
        );
    }

    // ────────────────────────── 시뮬레이션 ──────────────────────────

    private SimulationResult simulate(
            ModelBacktestRequestDto req, List<LocalDate> dates,
            Map<String, StrategySeries> strategySeries,
            Map<String, PriceSeries> symbolSeries,
            Map<String, PriceSeries> bondSeries,
            Map<String, PriceSeries> alternativeSeries,
            Map<String, Double> alternativeFixedRateById,
            Map<String, PriceSeries> fxSeries,
            double initial) {

        // 카테고리별 wallets
        Map<String, Double> strategyWallets = new LinkedHashMap<>();   // strategyId → KRW
        Map<String, Double> symbolWallets = new LinkedHashMap<>();     // ticker → KRW
        Map<String, Double> bondWallets = new LinkedHashMap<>();       // symbol → KRW
        Map<String, Double> altWallets = new LinkedHashMap<>();        // altKey → KRW
        Map<String, Double> cashWallets = new LinkedHashMap<>();       // currency code → KRW (KRW 환산값)
        double pendingCash = 0; // 주식 카테고리 대기 현금 (전략 미보유 슬롯 자본)

        // 초기 배분
        distributeAll(req, initial, strategyWallets, symbolWallets, bondWallets, altWallets, cashWallets);

        // 시리즈 인덱스/이전종가 추적
        Map<String, Integer> sIdx = new HashMap<>(); Map<String, Double> sPrev = new HashMap<>();
        for (String id : strategySeries.keySet()) { sIdx.put(id, -1); sPrev.put(id, -1.0); }
        Map<String, Integer> symIdx = new HashMap<>(); Map<String, Double> symPrev = new HashMap<>();
        for (String id : symbolSeries.keySet()) { symIdx.put(id, -1); symPrev.put(id, -1.0); }
        Map<String, Integer> bIdx = new HashMap<>(); Map<String, Double> bPrev = new HashMap<>();
        for (String id : bondSeries.keySet()) { bIdx.put(id, -1); bPrev.put(id, -1.0); }
        Map<String, Integer> aIdx = new HashMap<>(); Map<String, Double> aPrev = new HashMap<>();
        for (String id : alternativeSeries.keySet()) { aIdx.put(id, -1); aPrev.put(id, -1.0); }
        Map<String, Integer> fxIdx = new HashMap<>(); Map<String, Double> fxPrev = new HashMap<>();
        for (String id : fxSeries.keySet()) { fxIdx.put(id, -1); fxPrev.put(id, -1.0); }

        // 현금 holding 별 통화/금리 매핑
        Map<String, ModelBacktestRequestDto.CashHoldingDto> cashByCurrency = new HashMap<>();
        for (var c : safe(req.cashHoldings())) cashByCurrency.put(c.currency().toUpperCase(), c);

        // 대체 자산 holding 별 정보 매핑
        Map<String, ModelBacktestRequestDto.AlternativeHoldingDto> altByKey = new HashMap<>();
        for (var a : safe(req.alternativeHoldings())) altByKey.put(altKey(a), a);

        List<Double> equity = new ArrayList<>(dates.size());
        List<ModelBacktestResponseDto.AllocationSnapshot> snapshots = new ArrayList<>(dates.size());
        List<ModelBacktestResponseDto.RebalanceEvent> rebalanceEvents = new ArrayList<>();
        LocalDate lastRebalance = dates.get(0);
        LocalDate prevDate = null;

        // 일자별 holding 값 트래킹용 맵 (각 holdingId → 일자 인덱스별 값)
        Map<String, List<Double>> strategyHistory = new LinkedHashMap<>();
        Map<String, List<Double>> symbolHistory = new LinkedHashMap<>();
        Map<String, List<Double>> bondHistory = new LinkedHashMap<>();
        Map<String, List<Double>> alternativeHistory = new LinkedHashMap<>();
        Map<String, List<Double>> cashHistory = new LinkedHashMap<>();
        List<Double> pendingCashHistory = new ArrayList<>(dates.size());
        for (String k : strategyWallets.keySet()) strategyHistory.put(k, new ArrayList<>(dates.size()));
        for (String k : symbolWallets.keySet()) symbolHistory.put(k, new ArrayList<>(dates.size()));
        for (String k : bondWallets.keySet()) bondHistory.put(k, new ArrayList<>(dates.size()));
        for (String k : altWallets.keySet()) alternativeHistory.put(k, new ArrayList<>(dates.size()));
        for (String k : cashWallets.keySet()) cashHistory.put(k, new ArrayList<>(dates.size()));

        // 리밸런싱 인덱스 기록 (구간 분석용; 0은 시작 인덱스)
        List<Integer> rebalanceIdxList = new ArrayList<>();
        rebalanceIdxList.add(0);

        // 리밸런싱 직전 카테고리 스냅샷 (size == rebalanceIdxList.size() - 1, 시작점 제외)
        List<ModelBacktestResponseDto.AllocationSnapshot> preRebalanceSnapshots = new ArrayList<>();

        // 각 holding 별 "시장 변동만 누적한 가격 인덱스" (1.0 시작, 리밸런싱 영향 없음)
        Map<String, List<Double>> strategyPriceIdx = new LinkedHashMap<>();
        Map<String, List<Double>> symbolPriceIdx = new LinkedHashMap<>();
        Map<String, List<Double>> bondPriceIdx = new LinkedHashMap<>();
        Map<String, List<Double>> alternativePriceIdx = new LinkedHashMap<>();
        Map<String, List<Double>> cashPriceIdx = new LinkedHashMap<>();
        Map<String, Double> idxAccumStrategy = new HashMap<>();
        Map<String, Double> idxAccumSymbol = new HashMap<>();
        Map<String, Double> idxAccumBond = new HashMap<>();
        Map<String, Double> idxAccumAlt = new HashMap<>();
        Map<String, Double> idxAccumCash = new HashMap<>();
        Map<String, Double> idxPrevStrategy = new HashMap<>();
        Map<String, Double> idxPrevSymbol = new HashMap<>();
        Map<String, Double> idxPrevBond = new HashMap<>();
        Map<String, Double> idxPrevAlt = new HashMap<>();
        Map<String, Double> idxPrevFx = new HashMap<>();
        for (String k : strategyWallets.keySet()) { strategyPriceIdx.put(k, new ArrayList<>(dates.size())); idxAccumStrategy.put(k, 1.0); }
        for (String k : symbolWallets.keySet()) { symbolPriceIdx.put(k, new ArrayList<>(dates.size())); idxAccumSymbol.put(k, 1.0); }
        for (String k : bondWallets.keySet()) { bondPriceIdx.put(k, new ArrayList<>(dates.size())); idxAccumBond.put(k, 1.0); }
        for (String k : altWallets.keySet()) { alternativePriceIdx.put(k, new ArrayList<>(dates.size())); idxAccumAlt.put(k, 1.0); }
        for (String k : cashWallets.keySet()) { cashPriceIdx.put(k, new ArrayList<>(dates.size())); idxAccumCash.put(k, 1.0); }

        for (LocalDate today : dates) {
            int dayGap = prevDate == null ? 1 : (int) Math.max(1, ChronoUnit.DAYS.between(prevDate, today));

            // 7-0. 시장 가격 인덱스 누적 (리밸런싱 무관, 순수 시장 변동률만)
            //      → applyXxx 호출 전에 계산 (prev 맵은 시장 변동 추적용 별도 사용)
            updateAccum(strategySeries, idxAccumStrategy, idxPrevStrategy, today,
                    s -> s.equity);
            updateAccumPrice(symbolSeries, idxAccumSymbol, idxPrevSymbol, today);
            updateAccumPrice(bondSeries, idxAccumBond, idxPrevBond, today);
            updateAccumPrice(alternativeSeries, idxAccumAlt, idxPrevAlt, today);
            // 대체(fixed return)
            for (var e : alternativeFixedRateById.entrySet()) {
                double annual = e.getValue() / 100.0;
                double dailyFactor = Math.pow(1 + annual, dayGap / 365.25);
                idxAccumAlt.merge(e.getKey(), dailyFactor, (a, b) -> a * b);
            }
            // 현금: (1+rate)^(d/365.25) * fxChange
            for (var c : safe(req.cashHoldings())) {
                String ccy = c.currency().toUpperCase();
                double rateFactor = Math.pow(1 + c.annualRatePct() / 100.0, dayGap / 365.25);
                double fxFactor = 1.0;
                String fxSym = fxSymbolFor(ccy);
                if (fxSym != null && fxSeries.containsKey(fxSym)) {
                    var s = fxSeries.get(fxSym);
                    int idx2 = advanceIndex(s.dates, -1, today);
                    // 위 advanceIndex는 -1부터 시작해서 매번 다시 찾으므로 비효율적이지만 정확.
                    // 더 효율적으로는 별도 idx 맵을 두지만, 일자 수가 적당하므로 OK.
                    if (idx2 >= 0) {
                        double currFx = s.closes.get(idx2);
                        Double prevFx = idxPrevFx.get(fxSym);
                        if (prevFx != null && prevFx > 0) fxFactor = currFx / prevFx;
                        idxPrevFx.put(fxSym, currFx);
                    }
                }
                idxAccumCash.merge(ccy, rateFactor * fxFactor, (a, b) -> a * b);
            }

            // 7-1. 주식 카테고리 - 전략 (미보유시 pendingCash 이동)
            pendingCash = applyStrategyChange(strategyWallets, strategySeries, sIdx, sPrev, today, pendingCash);

            // 7-2. 주식 카테고리 - 종목 (buy & hold 가격 변동)
            applyPriceChange(symbolWallets, symbolSeries, symIdx, symPrev, today);

            // 7-3. 채권 ETF (buy & hold)
            applyPriceChange(bondWallets, bondSeries, bIdx, bPrev, today);

            // 7-4. 대체 자산
            for (var entry : new ArrayList<>(altWallets.entrySet())) {
                String key = entry.getKey();
                double w = entry.getValue();
                if (alternativeSeries.containsKey(key)) {
                    applyPriceChangeFor(altWallets, alternativeSeries, aIdx, aPrev, today, key);
                } else if (alternativeFixedRateById.containsKey(key)) {
                    // 부동산 등: 일별 (1 + annualRate)^(dayGap/365.25)
                    double annual = alternativeFixedRateById.get(key) / 100.0;
                    double dailyFactor = Math.pow(1 + annual, dayGap / 365.25);
                    altWallets.put(key, w * dailyFactor);
                }
            }

            // 7-5. 현금/통화 - 환율 변동 + 금리 이자
            for (var entry : new ArrayList<>(cashWallets.entrySet())) {
                String ccy = entry.getKey();
                double w = entry.getValue();
                var cashDef = cashByCurrency.get(ccy);
                if (cashDef == null) continue;
                double rateFactor = Math.pow(1 + cashDef.annualRatePct() / 100.0, dayGap / 365.25);
                w = w * rateFactor;

                // KRW 외 통화: 환율 변동 반영
                String fxSym = fxSymbolFor(ccy);
                if (fxSym != null && fxSeries.containsKey(fxSym)) {
                    var s = fxSeries.get(fxSym);
                    int idx = advanceIndex(s.dates, fxIdx.getOrDefault(fxSym, -1), today);
                    fxIdx.put(fxSym, idx);
                    if (idx >= 0) {
                        double currentFx = s.closes.get(idx);
                        double prevFx = fxPrev.getOrDefault(fxSym, -1.0);
                        if (prevFx > 0) {
                            double fxChange = currentFx / prevFx;
                            w = w * fxChange;
                        }
                        fxPrev.put(fxSym, currentFx);
                    }
                }
                cashWallets.put(ccy, w);
            }

            // 7-6. 카테고리 평가액
            double equityValue = sum(strategyWallets.values()) + sum(symbolWallets.values()) + pendingCash;
            double bondValue = sum(bondWallets.values());
            double altValue = sum(altWallets.values());
            double cashValue = sum(cashWallets.values());
            double totalValue = equityValue + bondValue + altValue + cashValue;

            // 7-7. 리밸런싱 체크
            if (shouldRebalance(today, lastRebalance, req.rebalanceFrequency())) {
                // 리밸런싱 직전 카테고리 스냅샷 저장 (구간 종료값으로 사용)
                preRebalanceSnapshots.add(new ModelBacktestResponseDto.AllocationSnapshot(
                        today.toString(),
                        equityValue - pendingCash,
                        bondValue,
                        altValue,
                        pendingCash,
                        cashValue
                ));
                rebalanceEvents.add(new ModelBacktestResponseDto.RebalanceEvent(
                        today.toString(), totalValue,
                        String.format(
                                "리밸런싱: 부동산은 매수/매도 없이 평가액 유지, 부동산 외 대체(금·은 등)는 (대체 목표 − 부동산) 만큼만 분배 — 주식 %.1f / 채권 %.1f / 대체 %.1f / 현금 %.1f %%",
                                req.equityPct(), req.bondPct(), req.alternativePct(), req.cashPct())
                ));
                rebalanceIdxList.add(equity.size()); // 현재 인덱스 = 곧 push될 위치

                LinkedHashMap<String, Double> preservedRealEstate = new LinkedHashMap<>();
                for (var a : safe(req.alternativeHoldings())) {
                    if (!"REAL_ESTATE".equalsIgnoreCase(a.kind())) continue;
                    String k = altKey(a);
                    Double v = altWallets.get(k);
                    if (v != null && v > 0) preservedRealEstate.put(k, v);
                }

                strategyWallets.clear(); symbolWallets.clear();
                bondWallets.clear(); altWallets.clear(); cashWallets.clear();
                pendingCash = 0;
                distributeOnRebalanceExcludingRealEstate(
                        req, totalValue, preservedRealEstate, strategyWallets, symbolWallets, bondWallets, altWallets, cashWallets);
                // 리밸런싱으로 새로 추가된 holding 키도 history에 등록
                for (String k : strategyWallets.keySet()) strategyHistory.computeIfAbsent(k, x -> initialZeros(equity.size()));
                for (String k : symbolWallets.keySet()) symbolHistory.computeIfAbsent(k, x -> initialZeros(equity.size()));
                for (String k : bondWallets.keySet()) bondHistory.computeIfAbsent(k, x -> initialZeros(equity.size()));
                for (String k : altWallets.keySet()) alternativeHistory.computeIfAbsent(k, x -> initialZeros(equity.size()));
                for (String k : cashWallets.keySet()) cashHistory.computeIfAbsent(k, x -> initialZeros(equity.size()));
                // 다음 일자부터 prev close 새로 시작 (현재가 = 새 기준점)
                for (var id : strategySeries.keySet()) sPrev.put(id, -1.0);
                for (var id : symbolSeries.keySet()) symPrev.put(id, -1.0);
                for (var id : bondSeries.keySet()) bPrev.put(id, -1.0);
                for (var id : alternativeSeries.keySet()) aPrev.put(id, -1.0);
                for (var id : fxSeries.keySet()) fxPrev.put(id, -1.0);
                lastRebalance = today;

                equityValue = sum(strategyWallets.values()) + sum(symbolWallets.values());
                bondValue = sum(bondWallets.values());
                altValue = sum(altWallets.values());
                cashValue = sum(cashWallets.values());
                totalValue = equityValue + bondValue + altValue + cashValue;
            }

            equity.add(totalValue);
            snapshots.add(new ModelBacktestResponseDto.AllocationSnapshot(
                    today.toString(),
                    equityValue - pendingCash,
                    bondValue,
                    altValue,
                    pendingCash,
                    cashValue
            ));

            // holding 별 일자 값 기록 (모든 history에 동일 길이 유지)
            recordHistory(strategyHistory, strategyWallets);
            recordHistory(symbolHistory, symbolWallets);
            recordHistory(bondHistory, bondWallets);
            recordHistory(alternativeHistory, altWallets);
            recordHistory(cashHistory, cashWallets);
            pendingCashHistory.add(pendingCash);

            // 시장 가격 인덱스 history (리밸런싱과 무관, 시작=1.0 누적 곱)
            recordAccum(strategyPriceIdx, idxAccumStrategy);
            recordAccum(symbolPriceIdx, idxAccumSymbol);
            recordAccum(bondPriceIdx, idxAccumBond);
            recordAccum(alternativePriceIdx, idxAccumAlt);
            recordAccum(cashPriceIdx, idxAccumCash);

            prevDate = today;
            // altByKey 미사용 경고 방지
            if (altByKey.isEmpty() && false) log.trace("nothing");
        }

        SimulationResult sr = new SimulationResult();
        sr.equity = equity;
        sr.snapshots = snapshots;
        sr.rebalanceEvents = rebalanceEvents;
        sr.strategyWallets = strategyWallets;
        sr.symbolWallets = symbolWallets;
        sr.bondWallets = bondWallets;
        sr.alternativeWallets = altWallets;
        sr.cashWallets = cashWallets;
        sr.pendingCash = pendingCash;
        sr.strategyHistory = strategyHistory;
        sr.symbolHistory = symbolHistory;
        sr.bondHistory = bondHistory;
        sr.alternativeHistory = alternativeHistory;
        sr.cashHistory = cashHistory;
        sr.pendingCashHistory = pendingCashHistory;
        sr.rebalanceIdxList = rebalanceIdxList;
        sr.preRebalanceSnapshots = preRebalanceSnapshots;
        sr.strategyPriceIdx = strategyPriceIdx;
        sr.symbolPriceIdx = symbolPriceIdx;
        sr.bondPriceIdx = bondPriceIdx;
        sr.alternativePriceIdx = alternativePriceIdx;
        sr.cashPriceIdx = cashPriceIdx;
        sr.equityHoldingsDef = req.equityHoldings();
        sr.bondHoldingsDef = req.bondHoldings();
        sr.alternativeHoldingsDef = req.alternativeHoldings();
        sr.cashHoldingsDef = req.cashHoldings();
        return sr;
    }

    private static void recordAccum(Map<String, List<Double>> idxHistory, Map<String, Double> accumNow) {
        for (var e : idxHistory.entrySet()) {
            Double v = accumNow.get(e.getKey());
            e.getValue().add(v != null ? v : 1.0);
        }
    }

    /** 가격 시리즈에서 prev → curr 곱셈으로 누적 인덱스 갱신 */
    private static void updateAccumPrice(
            Map<String, PriceSeries> seriesMap,
            Map<String, Double> accum, Map<String, Double> prev, LocalDate today) {
        for (var entry : seriesMap.entrySet()) {
            String key = entry.getKey();
            var s = entry.getValue();
            int idx = advanceIndex(s.dates, -1, today);
            if (idx < 0) continue;
            double curr = s.closes.get(idx);
            Double p = prev.get(key);
            if (p != null && p > 0) {
                accum.merge(key, curr / p, (a, b) -> a * b);
            }
            prev.put(key, curr);
        }
    }

    /** StrategySeries의 equity 곡선 기준으로 가격 인덱스 갱신 */
    private static void updateAccum(
            Map<String, StrategySeries> seriesMap,
            Map<String, Double> accum, Map<String, Double> prev, LocalDate today,
            java.util.function.Function<StrategySeries, List<Double>> seriesExtractor) {
        for (var entry : seriesMap.entrySet()) {
            String key = entry.getKey();
            var s = entry.getValue();
            int idx = advanceIndex(s.dates, -1, today);
            if (idx < 0) continue;
            double curr = seriesExtractor.apply(s).get(idx);
            Double p = prev.get(key);
            if (p != null && p > 0) {
                accum.merge(key, curr / p, (a, b) -> a * b);
            }
            prev.put(key, curr);
        }
    }

    private static List<Double> initialZeros(int n) {
        List<Double> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(0.0);
        return list;
    }

    private static void recordHistory(Map<String, List<Double>> history, Map<String, Double> currentWallets) {
        // 기존 키들 → 현재 wallet 값 (없으면 0)
        for (var entry : history.entrySet()) {
            Double v = currentWallets.get(entry.getKey());
            entry.getValue().add(v != null ? v : 0.0);
        }
        // currentWallets에 있는 새 키 (리밸런싱 등으로 추가)는 거의 없음. 안전상 누락된 키는 0 채움.
    }

    /**
     * SimulationResult의 history를 응답용 HoldingSeriesDto 리스트로 변환.
     */
    private List<ModelBacktestResponseDto.HoldingSeriesDto> buildHoldingsOverTime(
            SimulationResult sim, List<LocalDate> dates, ModelBacktestRequestDto req) {
        List<ModelBacktestResponseDto.HoldingSeriesDto> out = new ArrayList<>();
        int n = dates.size();

        // 주식: STRATEGY → strategyHistory(h.id()), SYMBOL → symbolHistory(h.id())
        if (req.equityHoldings() != null) {
            for (var h : req.equityHoldings()) {
                String type = h.kind() != null ? h.kind() : "STRATEGY";
                String key = h.id();
                if (key == null) continue;
                String disp = h.displayName() != null ? h.displayName() : key;
                if ("STRATEGY".equalsIgnoreCase(type)) {
                    List<Double> values = sim.strategyHistory.getOrDefault(key, zerosList(n));
                    List<Double> mri = sim.strategyPriceIdx.getOrDefault(key, onesList(n));
                    out.add(new ModelBacktestResponseDto.HoldingSeriesDto(
                            "EQUITY_STRATEGY", key, disp, values, mri));
                } else {
                    List<Double> values = sim.symbolHistory.getOrDefault(key, zerosList(n));
                    List<Double> mri = sim.symbolPriceIdx.getOrDefault(key, onesList(n));
                    out.add(new ModelBacktestResponseDto.HoldingSeriesDto(
                            "EQUITY_SYMBOL", key, disp, values, mri));
                }
            }
        }
        // 채권: key = symbol
        if (req.bondHoldings() != null) {
            for (var h : req.bondHoldings()) {
                String key = h.symbol();
                if (key == null) continue;
                List<Double> values = sim.bondHistory.getOrDefault(key, zerosList(n));
                List<Double> mri = sim.bondPriceIdx.getOrDefault(key, onesList(n));
                out.add(new ModelBacktestResponseDto.HoldingSeriesDto(
                        "BOND", key,
                        h.displayName() != null ? h.displayName() : key,
                        values, mri
                ));
            }
        }
        // 대체: key = altKey() (kind:symbol or kind:displayName)
        if (req.alternativeHoldings() != null) {
            for (var h : req.alternativeHoldings()) {
                String key = altKey(h);
                List<Double> values = sim.alternativeHistory.getOrDefault(key, zerosList(n));
                List<Double> mri = sim.alternativePriceIdx.getOrDefault(key, onesList(n));
                out.add(new ModelBacktestResponseDto.HoldingSeriesDto(
                        "ALTERNATIVE", key,
                        h.displayName() != null ? h.displayName() : key,
                        values, mri
                ));
            }
        }
        // 현금: key = currency 대문자
        if (req.cashHoldings() != null) {
            for (var h : req.cashHoldings()) {
                if (h.currency() == null) continue;
                String key = h.currency().toUpperCase();
                List<Double> values = sim.cashHistory.getOrDefault(key, zerosList(n));
                List<Double> mri = sim.cashPriceIdx.getOrDefault(key, onesList(n));
                out.add(new ModelBacktestResponseDto.HoldingSeriesDto(
                        "CASH", key,
                        h.displayName() != null ? h.displayName() : key,
                        values, mri
                ));
            }
        }
        // 주식 매수 대기 현금 (시장 변동 없음 → 인덱스 1.0 고정)
        if (sim.pendingCashHistory != null && !sim.pendingCashHistory.isEmpty()) {
            boolean hasAny = sim.pendingCashHistory.stream().anyMatch(v -> v != null && v > 0.0);
            if (hasAny) {
                out.add(new ModelBacktestResponseDto.HoldingSeriesDto(
                        "PENDING_CASH", "__pending__", "주식 매수 대기 현금",
                        sim.pendingCashHistory, onesList(n)
                ));
            }
        }
        return out;
    }

    private static List<Double> onesList(int n) {
        List<Double> l = new ArrayList<>(n);
        for (int i = 0; i < n; i++) l.add(1.0);
        return l;
    }

    private static List<Double> zerosList(int n) {
        List<Double> l = new ArrayList<>(n);
        for (int i = 0; i < n; i++) l.add(0.0);
        return l;
    }

    /**
     * 리밸런싱 인덱스 사이의 구간별 카테고리 수익률 계산.
     * snapshots[i] = AllocationSnapshot { equityValue, bondValue, alternativeValue, pendingCash, cashValue }
     * equityValue는 pendingCash 포함이 아닌 strategy+symbol 합으로 저장되어 있음 (snapshots 빌드 시 equityValue - pendingCash 사용했음)
     */
    private List<ModelBacktestResponseDto.RebalancePeriodDto> buildRebalancePeriods(
            SimulationResult sim, List<LocalDate> dates) {
        List<ModelBacktestResponseDto.RebalancePeriodDto> periods = new ArrayList<>();
        if (sim.snapshots == null || sim.snapshots.isEmpty()) return periods;

        // rebalanceIdxList: [0, rb1, rb2, ...]  (시작 인덱스 + 리밸런싱 발생 인덱스들)
        // preRebalanceSnapshots[i] = (i+1)번째 리밸런싱 직전의 카테고리 값 (= 구간 i의 종료값)
        // 마지막 구간은 시뮬레이션 종료 시점 snapshot 사용 (리밸런싱이 일어나지 않음)
        List<Integer> idxs = sim.rebalanceIdxList;
        int last = dates.size() - 1;

        for (int p = 0; p < idxs.size(); p++) {
            int s = idxs.get(p);
            int e = (p + 1 < idxs.size()) ? idxs.get(p + 1) : last;
            if (s < 0 || s >= sim.snapshots.size() || e <= s || e >= sim.snapshots.size()) continue;

            // 시작: 리밸런싱 직후 (이미 snapshots[s]에 저장된 값)
            var sStart = sim.snapshots.get(s);
            // 종료: 리밸런싱 직전 (preRebalanceSnapshots에서 가져옴) 또는 마지막 일자 snapshot
            ModelBacktestResponseDto.AllocationSnapshot sEnd;
            if (p + 1 < idxs.size() && p < sim.preRebalanceSnapshots.size()) {
                sEnd = sim.preRebalanceSnapshots.get(p);
            } else {
                sEnd = sim.snapshots.get(e);
            }

            double startTotal = sim.equity.get(s);
            // endTotal은 sEnd가 리밸런싱 직전이므로 동일 일자의 equity[e]와 같음 (리밸런싱은 자본 보존)
            double endTotal = sim.equity.get(e);
            double totalRet = pctReturn(startTotal, endTotal);

            // 주식 = 보유 자산 + 매수 대기 현금
            double eqStart = sStart.equityValue() + sStart.pendingCashValue();
            double eqEnd = sEnd.equityValue() + sEnd.pendingCashValue();
            double bdStart = sStart.bondValue();
            double bdEnd = sEnd.bondValue();
            double altStart = sStart.alternativeValue();
            double altEnd = sEnd.alternativeValue();
            double csStart = sStart.cashValue();
            double csEnd = sEnd.cashValue();

            var catReturns = new ModelBacktestResponseDto.CategoryReturnsDto(
                    eqStart, eqEnd, pctReturn(eqStart, eqEnd),
                    bdStart, bdEnd, pctReturn(bdStart, bdEnd),
                    altStart, altEnd, pctReturn(altStart, altEnd),
                    csStart, csEnd, pctReturn(csStart, csEnd),
                    sStart.pendingCashValue(), sEnd.pendingCashValue()
            );
            periods.add(new ModelBacktestResponseDto.RebalancePeriodDto(
                    p,
                    dates.get(s).toString(),
                    dates.get(e).toString(),
                    startTotal,
                    endTotal,
                    totalRet,
                    catReturns
            ));
        }
        return periods;
    }

    private static double pctReturn(double start, double end) {
        if (start <= 0) return 0.0;
        return (end / start - 1.0) * 100.0;
    }

    private void distributeAll(
            ModelBacktestRequestDto req, double total,
            Map<String, Double> strategyW, Map<String, Double> symbolW,
            Map<String, Double> bondW, Map<String, Double> altW, Map<String, Double> cashW) {

        double equityBucket = total * req.equityPct() / 100.0;
        double bondBucket = total * req.bondPct() / 100.0;
        double altBucket = total * req.alternativePct() / 100.0;
        double cashBucket = total * req.cashPct() / 100.0;

        // 주식: STRATEGY/SYMBOL 동일 비중 풀에서 weight 비율로 분배
        double eqWeightSum = 0;
        for (var h : safe(req.equityHoldings())) eqWeightSum += Math.max(0, h.weightPctWithinCategory());
        if (eqWeightSum > 0) {
            for (var h : safe(req.equityHoldings())) {
                double v = equityBucket * (Math.max(0, h.weightPctWithinCategory()) / eqWeightSum);
                if ("STRATEGY".equalsIgnoreCase(h.kind())) strategyW.merge(h.id(), v, Double::sum);
                else symbolW.merge(h.id(), v, Double::sum);
            }
        }

        distributeWeighted(bondBucket, safe(req.bondHoldings()),
                b -> b.symbol(), b -> b.weightPctWithinCategory(), bondW);

        // 대체: key = kind:symbol (REAL_ESTATE는 displayName 기반)
        double altSum = 0;
        for (var a : safe(req.alternativeHoldings())) altSum += Math.max(0, a.weightPctWithinCategory());
        if (altSum > 0) {
            for (var a : safe(req.alternativeHoldings())) {
                double v = altBucket * (Math.max(0, a.weightPctWithinCategory()) / altSum);
                altW.merge(altKey(a), v, Double::sum);
            }
        }

        // 현금: currency code 키
        double cashSum = 0;
        for (var c : safe(req.cashHoldings())) cashSum += Math.max(0, c.weightPctWithinCategory());
        if (cashSum > 0) {
            for (var c : safe(req.cashHoldings())) {
                double v = cashBucket * (Math.max(0, c.weightPctWithinCategory()) / cashSum);
                cashW.merge(c.currency().toUpperCase(), v, Double::sum);
            }
        } else if (cashBucket > 0) {
            // holding 없는데 cashPct만 있으면 KRW로 전체 할당
            cashW.merge("KRW", cashBucket, Double::sum);
        }
    }

    /**
     * 리밸런싱 전용 분배. 부동산(REAL_ESTATE)은 추가 매수/매도 없이 직전 평가액을 그대로 유지하지만,
     * 대체 카테고리 전체 비중(altPct)은 목표를 지킨다.
     *  - 부동산 평가액 ≤ 대체 목표액: 부동산 외 대체(금/은 등)가 (altTarget - reSum) 만큼 채움
     *  - 부동산 평가액 > 대체 목표액: 부동산 외 대체는 0 (부동산 매도 X), 나머지 카테고리는 (total - reSum)을 자기 비중 비율로 분배
     */
    private void distributeOnRebalanceExcludingRealEstate(
            ModelBacktestRequestDto req,
            double totalValue,
            Map<String, Double> preservedRealEstate,
            Map<String, Double> strategyW,
            Map<String, Double> symbolW,
            Map<String, Double> bondW,
            Map<String, Double> altW,
            Map<String, Double> cashW) {

        double reSum = preservedRealEstate.values().stream().mapToDouble(Double::doubleValue).sum();
        double altTarget = totalValue * req.alternativePct() / 100.0;

        double equityBucket;
        double bondBucket;
        double altBucket; // 부동산 외 대체(금/은 등)에 분배할 버킷
        double cashBucket;

        if (reSum >= altTarget) {
            // 부동산이 이미 대체 목표 비중을 초과 → 부동산 외 대체 자산은 매수 X, 부동산도 매도 X
            // 나머지 카테고리는 (totalValue - reSum)을 자기 비중 비율로 정규화 분배
            altBucket = 0.0;
            double remaining = Math.max(0.0, totalValue - reSum);
            double otherPctSum = req.equityPct() + req.bondPct() + req.cashPct();
            if (otherPctSum > 0) {
                equityBucket = remaining * req.equityPct() / otherPctSum;
                bondBucket = remaining * req.bondPct() / otherPctSum;
                cashBucket = remaining * req.cashPct() / otherPctSum;
            } else {
                equityBucket = 0.0;
                bondBucket = 0.0;
                cashBucket = 0.0;
            }
        } else {
            // 정상 케이스: 부동산 외 대체 자산이 (altTarget - reSum) 만큼 채워서 대체 카테고리 합계 = altTarget
            altBucket = altTarget - reSum;
            equityBucket = totalValue * req.equityPct() / 100.0;
            bondBucket = totalValue * req.bondPct() / 100.0;
            cashBucket = totalValue * req.cashPct() / 100.0;
        }

        double eqWeightSum = 0;
        for (var h : safe(req.equityHoldings())) eqWeightSum += Math.max(0, h.weightPctWithinCategory());
        if (eqWeightSum > 0) {
            for (var h : safe(req.equityHoldings())) {
                double v = equityBucket * (Math.max(0, h.weightPctWithinCategory()) / eqWeightSum);
                if ("STRATEGY".equalsIgnoreCase(h.kind())) strategyW.merge(h.id(), v, Double::sum);
                else symbolW.merge(h.id(), v, Double::sum);
            }
        }

        distributeWeighted(bondBucket, safe(req.bondHoldings()),
                ModelBacktestRequestDto.BondHoldingDto::symbol,
                ModelBacktestRequestDto.BondHoldingDto::weightPctWithinCategory, bondW);

        double altSumNonRe = 0;
        List<ModelBacktestRequestDto.AlternativeHoldingDto> nonRealEstateAlts = new ArrayList<>();
        for (var a : safe(req.alternativeHoldings())) {
            if ("REAL_ESTATE".equalsIgnoreCase(a.kind())) continue;
            altSumNonRe += Math.max(0, a.weightPctWithinCategory());
            nonRealEstateAlts.add(a);
        }
        if (!nonRealEstateAlts.isEmpty() && altSumNonRe > 0) {
            for (var a : nonRealEstateAlts) {
                double v = altBucket * (Math.max(0, a.weightPctWithinCategory()) / altSumNonRe);
                altW.merge(altKey(a), v, Double::sum);
            }
        } else if (altBucket > 0) {
            cashBucket += altBucket;
        }

        double cashSum = 0;
        for (var c : safe(req.cashHoldings())) cashSum += Math.max(0, c.weightPctWithinCategory());
        if (cashSum > 0) {
            for (var c : safe(req.cashHoldings())) {
                double v = cashBucket * (Math.max(0, c.weightPctWithinCategory()) / cashSum);
                cashW.merge(c.currency().toUpperCase(), v, Double::sum);
            }
        } else if (cashBucket > 0) {
            cashW.merge("KRW", cashBucket, Double::sum);
        }

        for (var e : preservedRealEstate.entrySet()) {
            altW.put(e.getKey(), e.getValue());
        }
    }

    private <T> void distributeWeighted(double bucket, List<T> items,
                                        java.util.function.Function<T, String> keyFn,
                                        java.util.function.ToDoubleFunction<T> weightFn,
                                        Map<String, Double> target) {
        if (items.isEmpty() || bucket <= 0) return;
        double sum = 0; for (T t : items) sum += Math.max(0, weightFn.applyAsDouble(t));
        if (sum <= 0) {
            double per = bucket / items.size();
            for (T t : items) target.merge(keyFn.apply(t), per, Double::sum);
        } else {
            for (T t : items) {
                double v = bucket * Math.max(0, weightFn.applyAsDouble(t)) / sum;
                target.merge(keyFn.apply(t), v, Double::sum);
            }
        }
    }

    /** 전략 holding: 보유 중이면 자산곡선 변화율 적용, 미보유면 wallet → pendingCash */
    private double applyStrategyChange(
            Map<String, Double> wallets, Map<String, StrategySeries> seriesMap,
            Map<String, Integer> idxMap, Map<String, Double> prevMap, LocalDate today, double pendingPool) {
        for (var entry : new ArrayList<>(wallets.entrySet())) {
            String id = entry.getKey();
            double w = entry.getValue();
            StrategySeries s = seriesMap.get(id);
            if (s == null) continue;
            int idx = advanceIndex(s.dates, idxMap.getOrDefault(id, -1), today);
            idxMap.put(id, idx);
            if (idx < 0) continue;
            double curr = s.equity.get(idx);
            double prev = prevMap.getOrDefault(id, -1.0);
            if (prev <= 0) { prevMap.put(id, curr); continue; }
            boolean held = s.heldDates.contains(today);
            if (held) {
                double ratio = curr / prev;
                wallets.put(id, w * ratio);
            } else {
                pendingPool += w;
                wallets.put(id, 0.0);
            }
            prevMap.put(id, curr);
        }
        return pendingPool;
    }

    /** buy & hold 가격 변동 적용 */
    private void applyPriceChange(Map<String, Double> wallets, Map<String, PriceSeries> seriesMap,
                                  Map<String, Integer> idxMap, Map<String, Double> prevMap, LocalDate today) {
        for (var entry : new ArrayList<>(wallets.entrySet())) {
            applyPriceChangeFor(wallets, seriesMap, idxMap, prevMap, today, entry.getKey());
        }
    }

    private void applyPriceChangeFor(Map<String, Double> wallets, Map<String, PriceSeries> seriesMap,
                                     Map<String, Integer> idxMap, Map<String, Double> prevMap,
                                     LocalDate today, String key) {
        PriceSeries s = seriesMap.get(key);
        if (s == null) return;
        Double w = wallets.get(key);
        if (w == null) return;
        int idx = advanceIndex(s.dates, idxMap.getOrDefault(key, -1), today);
        idxMap.put(key, idx);
        if (idx < 0) return;
        double curr = s.closes.get(idx);
        double prev = prevMap.getOrDefault(key, -1.0);
        if (prev <= 0) { prevMap.put(key, curr); return; }
        double ratio = curr / prev;
        wallets.put(key, w * ratio);
        prevMap.put(key, curr);
    }

    private static int advanceIndex(List<LocalDate> dates, int idx, LocalDate today) {
        while (idx + 1 < dates.size() && !dates.get(idx + 1).isAfter(today)) idx++;
        return idx;
    }

    // ────────────────────────── 데이터 로드 ──────────────────────────

    private StrategySeries runStrategyBacktest(
            ModelBacktestRequestDto.EquityHoldingDto h, Timeframe tf,
            String startDate, String endDate, double initial, List<String> warnings) {
        try {
            BacktestRequestDto req = new BacktestRequestDto(
                    new StrategyParamsDto("BUILDER", Map.of("strategyId", h.id())),
                    List.of(),
                    new BacktestConfigDto(initial, 0.001, 0.0005),
                    null, null, false, false,
                    null,
                    tf.name(), tf.name(),
                    startDate, endDate
            );
            BacktestResponseDto resp = backtestApiService.runBacktest(req);
            if (resp == null) return null;
            List<Double> equity = resp.equityCurve();
            List<EquityPointDto> points = resp.equityCurvePoints();
            List<TradeDto> trades = resp.trades();
            if (equity == null || equity.isEmpty()) {
                warnings.add("[" + h.displayName() + "] 전략 자산곡선 비어있음");
                return null;
            }
            List<LocalDate> dates = new ArrayList<>();
            if (points != null && !points.isEmpty()) {
                for (var p : points) dates.add(parseToDate(p.timestamp()));
            } else if (resp.candleSeries() != null && !resp.candleSeries().isEmpty()) {
                for (var c : resp.candleSeries()) dates.add(parseToDate(c.timestamp()));
            } else {
                LocalDate s = LocalDate.parse(startDate), e = LocalDate.parse(endDate);
                long total = e.toEpochDay() - s.toEpochDay();
                for (int i = 0; i < equity.size(); i++) {
                    long off = total * i / Math.max(1, equity.size() - 1);
                    dates.add(s.plusDays(off));
                }
            }
            int n = Math.min(equity.size(), dates.size());
            equity = equity.subList(0, n); dates = dates.subList(0, n);

            java.util.Set<LocalDate> heldDates = new java.util.HashSet<>();
            if (trades != null) {
                for (TradeDto t : trades) {
                    LocalDate eIn = parseToDate(t.entryTime());
                    LocalDate eOut = parseToDate(t.exitTime());
                    if (eIn == null) continue;
                    LocalDate cursor = eIn;
                    LocalDate stop = eOut != null ? eOut : dates.get(dates.size() - 1);
                    while (!cursor.isAfter(stop)) { heldDates.add(cursor); cursor = cursor.plusDays(1); }
                }
            }
            return new StrategySeries(h.id(), h.displayName(), dates, equity, heldDates);
        } catch (Exception e) {
            log.warn("[Model] strategy backtest 실패: {} - {}", h.id(), e.getMessage());
            warnings.add("[" + h.displayName() + "] 백테스트 실패: " + e.getMessage());
            return null;
        }
    }

    private PriceSeries loadPriceSeries(String symbol, Timeframe tf, LocalDate start, LocalDate end, List<String> warnings) {
        if (symbol == null || symbol.isBlank()) return null;
        try {
            var loadRes = marketDataService.load(symbol, tf, start, end);
            if (loadRes.bars() == null || loadRes.bars().isEmpty()) {
                warnings.add("[" + symbol + "] 시장 데이터를 불러올 수 없습니다.");
                return null;
            }
            List<LocalDate> dates = new ArrayList<>();
            List<Double> closes = new ArrayList<>();
            for (Bar b : loadRes.bars()) {
                dates.add(b.timestamp().toLocalDate());
                closes.add(b.close());
            }
            return new PriceSeries(symbol, dates, closes);
        } catch (Exception e) {
            warnings.add("[" + symbol + "] 데이터 로드 실패: " + e.getMessage());
            return null;
        }
    }

    private List<Double> loadBenchmarkCurve(String symbol, Timeframe tf, List<LocalDate> dates,
                                            double initial, List<String> warnings) {
        List<Double> curve = new ArrayList<>(java.util.Collections.nCopies(dates.size(), initial));
        if (symbol == null || symbol.isBlank()) return curve;
        try {
            var loadRes = marketDataService.load(symbol, tf, dates.get(0), dates.get(dates.size() - 1));
            if (loadRes.bars() == null || loadRes.bars().isEmpty()) {
                warnings.add("벤치마크(" + symbol + ") 데이터를 불러올 수 없습니다.");
                return curve;
            }
            TreeMap<LocalDate, Double> closeByDate = new TreeMap<>();
            double base = -1;
            for (Bar b : loadRes.bars()) {
                if (base < 0) base = b.close();
                closeByDate.put(b.timestamp().toLocalDate(), b.close());
            }
            if (base <= 0) return curve;
            double last = initial;
            for (int i = 0; i < dates.size(); i++) {
                var floor = closeByDate.floorEntry(dates.get(i));
                if (floor != null) last = initial * (floor.getValue() / base);
                curve.set(i, last);
            }
        } catch (Exception e) {
            warnings.add("벤치마크 로드 실패: " + e.getMessage());
        }
        return curve;
    }

    // ────────────────────────── 유틸 ──────────────────────────

    private void validate(ModelBacktestRequestDto req) {
        if (req.startDate() == null || req.endDate() == null) {
            throw new IllegalArgumentException("startDate/endDate 필요");
        }
        try { LocalDate.parse(req.startDate()); LocalDate.parse(req.endDate()); }
        catch (DateTimeParseException e) { throw new IllegalArgumentException("날짜 형식 오류: " + e.getMessage()); }
        double sum = req.equityPct() + req.bondPct() + req.alternativePct() + req.cashPct();
        if (Math.abs(sum - 100.0) > 0.5) {
            throw new IllegalArgumentException("자산군 비중 합이 100%가 아닙니다: " + sum);
        }
    }

    private static <T> List<T> safe(List<T> l) { return l == null ? List.of() : l; }
    private static double sum(java.util.Collection<Double> values) {
        double s = 0; for (Double v : values) if (v != null) s += v; return s;
    }

    private static boolean shouldRebalance(LocalDate today, LocalDate lastRebalance, String freq) {
        if (freq == null || "NONE".equalsIgnoreCase(freq)) return false;
        long months = ChronoUnit.MONTHS.between(lastRebalance, today);
        return switch (freq.toUpperCase()) {
            case "MONTHLY" -> months >= 1;
            case "QUARTERLY" -> months >= 3;
            case "SEMI_ANNUAL" -> months >= 6;
            case "ANNUAL" -> months >= 12;
            default -> false;
        };
    }

    private static LocalDate parseToDate(String iso) {
        if (iso == null || iso.isBlank()) return null;
        try { return LocalDate.parse(iso.substring(0, Math.min(10, iso.length()))); }
        catch (Exception e) {
            try { return LocalDateTime.parse(iso).toLocalDate(); }
            catch (Exception ignored) { return null; }
        }
    }

    private static String altKey(ModelBacktestRequestDto.AlternativeHoldingDto a) {
        return a.kind().toUpperCase() + ":" + (a.symbol() != null && !a.symbol().isBlank()
                ? a.symbol() : a.displayName());
    }

    /** 통화 코드 → Yahoo Finance FX 심볼 (KRW 환산용). KRW는 null. */
    private static String fxSymbolFor(String currency) {
        if (currency == null) return null;
        return switch (currency.toUpperCase()) {
            case "KRW" -> null;
            case "USD" -> "KRW=X";       // 1 USD → KRW
            case "JPY" -> "JPYKRW=X";
            case "CNY" -> "CNYKRW=X";
            case "EUR" -> "EURKRW=X";
            case "GBP" -> "GBPKRW=X";
            default -> null;
        };
    }

    private ModelBacktestResponseDto.FinalAllocationDto buildFinalAllocation(SimulationResult sim) {
        double eqV = sum(sim.strategyWallets.values()) + sum(sim.symbolWallets.values());
        double bdV = sum(sim.bondWallets.values());
        double altV = sum(sim.alternativeWallets.values());
        double pending = sim.pendingCash;
        double cashV = sum(sim.cashWallets.values());
        double total = eqV + bdV + altV + pending + cashV;
        double safeTotal = total > 0 ? total : 1;
        return new ModelBacktestResponseDto.FinalAllocationDto(
                eqV, bdV, altV, pending, cashV, total,
                eqV / safeTotal * 100.0,
                bdV / safeTotal * 100.0,
                altV / safeTotal * 100.0,
                pending / safeTotal * 100.0,
                cashV / safeTotal * 100.0
        );
    }

    private ModelBacktestResponseDto.MetricsDto computeMetrics(List<Double> equity, List<Double> benchmark, List<LocalDate> dates) {
        if (equity == null || equity.isEmpty())
            return new ModelBacktestResponseDto.MetricsDto(0, 0, 0, 0, 0, 0, 0);
        double initial = equity.get(0);
        double last = equity.get(equity.size() - 1);
        double totalRetPct = (last / initial - 1) * 100;
        long days = ChronoUnit.DAYS.between(dates.get(0), dates.get(dates.size() - 1));
        double years = Math.max(1, days) / 365.25;
        double cagr = (Math.pow(last / initial, 1.0 / years) - 1) * 100;
        double peak = initial, mdd = 0;
        for (double v : equity) {
            if (v > peak) peak = v;
            double dd = (v - peak) / peak;
            if (dd < mdd) mdd = dd;
        }
        double[] daily = new double[equity.size() - 1];
        for (int i = 1; i < equity.size(); i++) daily[i - 1] = equity.get(i) / equity.get(i - 1) - 1;
        double mean = 0; for (double d : daily) mean += d; mean /= Math.max(1, daily.length);
        double var = 0; for (double d : daily) var += (d - mean) * (d - mean); var /= Math.max(1, daily.length);
        double vol = Math.sqrt(var) * Math.sqrt(TRADING_DAYS_PER_YEAR) * 100;
        double sharpe = vol > 0 ? (mean * TRADING_DAYS_PER_YEAR) / (vol / 100) : 0;
        double benchRet = 0, alpha = 0;
        if (benchmark != null && !benchmark.isEmpty()) {
            benchRet = (benchmark.get(benchmark.size() - 1) / benchmark.get(0) - 1) * 100;
            alpha = totalRetPct - benchRet;
        }
        return new ModelBacktestResponseDto.MetricsDto(totalRetPct, cagr, mdd * 100, vol, sharpe, benchRet, alpha);
    }

    private ModelBacktestResponseDto emptyResponse(ModelBacktestRequestDto req, List<String> warnings) {
        return new ModelBacktestResponseDto(
                req.modelName() != null ? req.modelName() : "Model",
                List.of(), List.of(), List.of(), List.of(),
                new ModelBacktestResponseDto.FinalAllocationDto(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
                new ModelBacktestResponseDto.MetricsDto(0, 0, 0, 0, 0, 0, 0),
                List.of(),
                List.of(),
                List.of(),
                warnings
        );
    }

    // ────────────────────────── 내부 데이터 클래스 ──────────────────────────

    private static class StrategySeries {
        final String id, displayName;
        final List<LocalDate> dates;
        final List<Double> equity;
        final java.util.Set<LocalDate> heldDates;
        StrategySeries(String id, String displayName, List<LocalDate> dates, List<Double> equity, java.util.Set<LocalDate> heldDates) {
            this.id = id; this.displayName = displayName; this.dates = dates;
            this.equity = equity; this.heldDates = heldDates;
        }
    }

    private static class PriceSeries {
        final String symbol;
        final List<LocalDate> dates;
        final List<Double> closes;
        PriceSeries(String symbol, List<LocalDate> dates, List<Double> closes) {
            this.symbol = symbol; this.dates = dates; this.closes = closes;
        }
    }

    private static class SimulationResult {
        List<Double> equity;
        List<ModelBacktestResponseDto.AllocationSnapshot> snapshots;
        List<ModelBacktestResponseDto.RebalanceEvent> rebalanceEvents;
        Map<String, Double> strategyWallets;
        Map<String, Double> symbolWallets;
        Map<String, Double> bondWallets;
        Map<String, Double> alternativeWallets;
        Map<String, Double> cashWallets;
        double pendingCash;
        Map<String, List<Double>> strategyHistory;
        Map<String, List<Double>> symbolHistory;
        Map<String, List<Double>> bondHistory;
        Map<String, List<Double>> alternativeHistory;
        Map<String, List<Double>> cashHistory;
        List<Double> pendingCashHistory;
        List<Integer> rebalanceIdxList;
        List<ModelBacktestResponseDto.AllocationSnapshot> preRebalanceSnapshots;
        Map<String, List<Double>> strategyPriceIdx;
        Map<String, List<Double>> symbolPriceIdx;
        Map<String, List<Double>> bondPriceIdx;
        Map<String, List<Double>> alternativePriceIdx;
        Map<String, List<Double>> cashPriceIdx;
        List<ModelBacktestRequestDto.EquityHoldingDto> equityHoldingsDef;
        List<ModelBacktestRequestDto.BondHoldingDto> bondHoldingsDef;
        List<ModelBacktestRequestDto.AlternativeHoldingDto> alternativeHoldingsDef;
        List<ModelBacktestRequestDto.CashHoldingDto> cashHoldingsDef;
    }
}
