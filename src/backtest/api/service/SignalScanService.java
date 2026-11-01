package backtest.api.service;

import backtest.api.dto.RuleGroupDto;
import backtest.api.dto.SignalDefinition;
import backtest.api.dto.SignalScanRequestDto;
import backtest.api.dto.SignalScanResultDto;
import backtest.builder.RuleCombineMode;
import backtest.engine.Bar;
import backtest.engine.Position;
import backtest.engine.Signal;
import backtest.engine.StrategyContext;
import backtest.engine.data.Timeframe;
import backtest.engine.indicator.IndicatorService;
import backtest.engine.rule.CompositeEntryRule;
import backtest.engine.rule.EntryRule;
import backtest.service.MarketDataService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * 시그널 스캐너: 저장된 시그널의 진입 규칙을 종목들의 최신 봉에 적용해
 * "가장 최근 거래일 기준 매수 신호"가 발생한 종목을 찾는다.
 */
@Service
public class SignalScanService {

    private static final Logger log = LoggerFactory.getLogger(SignalScanService.class);
    private static final int DEFAULT_MAX_CANDIDATES = 100;
    private static final int LOOKBACK_DAYS = 420; // 200기간 지표 워밍업 여유
    private static final int PARALLELISM = 8;

    private final SignalService signalService;
    private final IndustryCatalogService industryCatalogService;
    private final MarketDataService marketDataService;

    public SignalScanService(SignalService signalService,
                             IndustryCatalogService industryCatalogService,
                             MarketDataService marketDataService) {
        this.signalService = signalService;
        this.industryCatalogService = industryCatalogService;
        this.marketDataService = marketDataService;
    }

    public SignalScanResultDto scan(SignalScanRequestDto req) {
        List<String> warnings = new ArrayList<>();

        SignalDefinition signal = signalService.getById(req.signalId())
                .orElseThrow(() -> new IllegalArgumentException("시그널을 찾을 수 없습니다: " + req.signalId()));

        EntryRule entryRule = buildEntryRule(signal.entryRuleGroups());
        if (entryRule == null) {
            throw new IllegalArgumentException("시그널에 유효한 진입 규칙이 없습니다.");
        }

        // 1) 후보 종목 (섹터 필터 + 시총 내림차순)
        List<String> sectorFilter = normalizeSectors(req.sectors());
        List<IndustryCatalogService.CatalogConstituent> all = industryCatalogService.getAllConstituents(sectorFilter);

        // 2) 거래소 필터
        Set<String> exchanges = normalizeExchanges(req.exchanges());
        List<IndustryCatalogService.CatalogConstituent> filtered = new ArrayList<>();
        for (var c : all) {
            String ex = classifyExchange(c.ticker());
            if (exchanges.isEmpty() || exchanges.contains(ex)) {
                filtered.add(c);
            }
        }
        int candidateCount = filtered.size();

        // 3) 평가 대상 상한 (시총 상위)
        int max = req.maxCandidates() != null && req.maxCandidates() > 0
                ? Math.min(req.maxCandidates(), 300)
                : DEFAULT_MAX_CANDIDATES;
        if (filtered.size() > max) {
            warnings.add("후보 " + filtered.size() + "개 중 시가총액 상위 " + max + "개만 평가했습니다.");
            filtered = filtered.subList(0, max);
        }

        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(LOOKBACK_DAYS);

        // 4) 종목별 병렬 평가
        ExecutorService pool = Executors.newFixedThreadPool(PARALLELISM);
        List<SignalScanResultDto.Match> matches = Collections.synchronizedList(new ArrayList<>());
        int scanned = 0;
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (var c : filtered) {
                tasks.add(() -> {
                    try {
                        evaluateSymbol(c, entryRule, start, end, matches);
                    } catch (Exception e) {
                        log.debug("스캔 실패 {}: {}", c.ticker(), e.getMessage());
                    }
                    return null;
                });
            }
            List<Future<Void>> futures = pool.invokeAll(tasks);
            for (Future<Void> f : futures) {
                try { f.get(); scanned++; } catch (Exception ignored) { /* counted as scanned attempt */ }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            warnings.add("스캔이 중단되었습니다.");
        } finally {
            pool.shutdownNow();
        }

        List<SignalScanResultDto.Match> sorted = new ArrayList<>(matches);
        sorted.sort(Comparator.comparingDouble(SignalScanResultDto.Match::marketCap).reversed());

        return new SignalScanResultDto(sorted, candidateCount, scanned, warnings);
    }

    private void evaluateSymbol(IndustryCatalogService.CatalogConstituent c, EntryRule entryRule,
                                LocalDate start, LocalDate end,
                                List<SignalScanResultDto.Match> out) {
        MarketDataService.LoadResult lr = marketDataService.load(c.ticker(), Timeframe.D1, start, end);
        List<Bar> bars = lr.bars();
        if (bars == null || bars.size() < 2) return;

        int last = bars.size() - 1;
        IndicatorService indicatorService = new IndicatorService();
        Position noPosition = null;
        StrategyContext ctx = new StrategyContext(
                bars, last, noPosition, 1_000_000.0, 1_000_000.0, indicatorService);

        Signal sig = entryRule.evaluate(ctx);
        if (sig != Signal.BUY) return;

        double lastClose = bars.get(last).close();
        double prevClose = bars.get(last - 1).close();
        double changePct = prevClose > 0 ? (lastClose / prevClose - 1.0) * 100.0 : 0.0;
        String lastDate = bars.get(last).timestamp().toLocalDate().toString();

        out.add(new SignalScanResultDto.Match(
                c.ticker(), c.companyName(), classifyExchange(c.ticker()), c.sector(),
                c.marketCap(), lastClose, prevClose, changePct, lastDate));
    }

    /** 진입 규칙 그룹 → EntryRule (그룹 내 AND, 그룹 간 OR). */
    private EntryRule buildEntryRule(List<RuleGroupDto> groups) {
        if (groups == null || groups.isEmpty()) return null;
        List<EntryRule> groupRules = new ArrayList<>();
        for (RuleGroupDto g : groups) {
            if (!g.enabled() || g.conditions() == null || g.conditions().isEmpty()) continue;
            EntryRule r = RuleEngine.buildEntryRule(g.conditions(), RuleCombineMode.AND);
            if (r != null) groupRules.add(r);
        }
        if (groupRules.isEmpty()) return null;
        if (groupRules.size() == 1) return groupRules.get(0);
        return new CompositeEntryRule(groupRules, false); // OR
    }

    private static List<String> normalizeSectors(List<String> sectors) {
        if (sectors == null) return List.of();
        if (sectors.stream().anyMatch(s -> "ALL".equalsIgnoreCase(s))) return List.of();
        return sectors.stream().filter(s -> s != null && !s.isBlank()).toList();
    }

    private static Set<String> normalizeExchanges(List<String> exchanges) {
        if (exchanges == null || exchanges.isEmpty()) return Set.of();
        if (exchanges.stream().anyMatch(s -> "ALL".equalsIgnoreCase(s))) return Set.of();
        java.util.Set<String> out = new java.util.HashSet<>();
        for (String e : exchanges) {
            if (e == null) continue;
            String u = e.trim().toUpperCase();
            if (u.equals("NASDAQ") || u.equals("NYSE")) out.add(u);
        }
        return out;
    }

    /**
     * 거래소 best-effort 분류. 카탈로그에 거래소 정보가 없어, 알려진 NASDAQ 상장 종목 집합으로 판별한다.
     * NASDAQ 집합에 없으면 NYSE로 간주한다. (참고용 분류)
     */
    private static String classifyExchange(String ticker) {
        return NASDAQ_TICKERS.contains(ticker.toUpperCase()) ? "NASDAQ" : "NYSE";
    }

    private static final Set<String> NASDAQ_TICKERS = Set.of(
            // Mega/large-cap tech
            "AAPL", "MSFT", "GOOGL", "GOOG", "AMZN", "META", "NVDA", "AVGO", "TSLA", "ADBE",
            "CSCO", "NFLX", "AMD", "INTC", "QCOM", "TXN", "AMAT", "INTU", "MU", "LRCX",
            "ADI", "KLAC", "SNPS", "CDNS", "MRVL", "NXPI", "MCHP", "ASML", "ADP", "PYPL",
            "ABNB", "PANW", "CRWD", "FTNT", "ZS", "DDOG", "TEAM", "WDAY", "ANSS", "CDW",
            "ON", "MPWR", "SWKS", "QRVO", "TER", "ENPH", "FSLR", "ALGN", "MTCH", "EA",
            "TTWO", "ROKU", "PINS", "SNAP", "LYFT", "DASH", "ZM", "OKTA", "NET", "MDB",
            "SNOW", "PLTR", "COIN", "HOOD", "AFRM", "DKNG", "RBLX", "U", "TTD", "DOCU",
            // Consumer / staples / health on NASDAQ
            "PEP", "COST", "MDLZ", "MNST", "KDP", "KHC", "SBUX", "MAR", "ORLY", "ROST",
            "LULU", "PDD", "JD", "BIDU", "MELI",
            "AMGN", "GILD", "REGN", "VRTX", "MRNA", "BIIB", "ILMN", "IDXX", "DXCM", "SGEN",
            "BMRN", "ALNY", "INCY", "EXAS",
            // Financials / industrials / comm on NASDAQ
            "NDAQ", "CME", "CINF", "FITB", "PFG", "TROW", "CSGP", "PAYX", "FAST", "ODFL",
            "CTAS", "VRSK", "EXC", "XEL", "AEP", "WBD", "CMCSA", "CHTR", "TMUS", "DISH",
            "HON"
    );
}
