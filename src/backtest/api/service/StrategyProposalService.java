package backtest.api.service;

import backtest.builder.StrategyBuilder;
import backtest.builder.UserStrategyDefinition;
import backtest.engine.Bar;
import backtest.engine.Position;
import backtest.engine.Signal;
import backtest.engine.Strategy;
import backtest.engine.StrategyContext;
import backtest.engine.StrategySignal;
import backtest.engine.data.Timeframe;
import backtest.engine.data.ValuationLookup;
import backtest.engine.indicator.IndicatorService;
import backtest.service.FundamentalDataService;
import backtest.service.MarketDataService;
import backtest.trading.OrderProposal;
import backtest.trading.OrderProposalService;
import backtest.trading.OrderSide;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 저장된 전략을 최근 시세에 적용해 주문 "제안"을 만든다.
 *
 * 백테스트 엔진(신호 평가)과 실매매(주문 제안)를 잇는 다리 역할이며,
 * 이 클래스만 양쪽에 의존한다 — backtest.trading 패키지는 엔진을 모른다.
 *
 * 안전: 제안은 항상 PENDING으로 만들어질 뿐, 주문이 전송되지 않는다.
 * 전송은 사용자가 승인할 때만 일어난다.
 */
@Service
public class StrategyProposalService {

    private static final Logger log = LoggerFactory.getLogger(StrategyProposalService.class);

    /** 지표 계산에 필요한 과거 구간 (충분히 넉넉하게) */
    private static final int LOOKBACK_DAYS = 400;

    private final UserStrategyService userStrategyService;
    private final MarketDataService marketDataService;
    private final FundamentalDataService fundamentalDataService;
    private final OrderProposalService proposalService;

    public StrategyProposalService(UserStrategyService userStrategyService,
                                   MarketDataService marketDataService,
                                   FundamentalDataService fundamentalDataService,
                                   OrderProposalService proposalService) {
        this.userStrategyService = userStrategyService;
        this.marketDataService = marketDataService;
        this.fundamentalDataService = fundamentalDataService;
        this.proposalService = proposalService;
    }

    /** 종목별 평가 결과. 신호가 없어도 왜 없는지 알 수 있도록 남긴다. */
    public record Evaluation(String symbol, String signal, Double lastClose,
                             String lastDate, String proposalId, String note) {}

    public record Result(List<Evaluation> evaluations, int proposalCount) {}

    /**
     * 전략을 여러 종목에 적용해, 매수/매도 신호가 난 종목에 대해 주문 제안을 만든다.
     *
     * @param quantity 제안에 사용할 주문 수량 (신호당 동일 수량)
     * @param exchange 거래소 코드 (NASD/NYSE/AMEX)
     */
    public Result generate(String strategyId, List<String> symbols, int quantity, String exchange) {
        UserStrategyDefinition def = userStrategyService.getById(strategyId)
                .orElseThrow(() -> new IllegalArgumentException("전략을 찾을 수 없습니다: " + strategyId));
        if (symbols == null || symbols.isEmpty()) {
            throw new IllegalArgumentException("종목을 1개 이상 지정하세요.");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("주문수량은 1 이상이어야 합니다.");
        }

        Strategy strategy = StrategyBuilder.fromDefinition(def);
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(LOOKBACK_DAYS);

        List<Evaluation> evaluations = new ArrayList<>();
        int created = 0;

        for (String raw : symbols) {
            String symbol = raw != null ? raw.trim().toUpperCase() : "";
            if (symbol.isEmpty()) continue;
            try {
                Evaluation ev = evaluateOne(strategy, def, symbol, start, end, quantity, exchange);
                evaluations.add(ev);
                if (ev.proposalId() != null) created++;
            } catch (Exception e) {
                log.warn("[Proposal] {} 평가 실패: {}", symbol, e.getMessage());
                evaluations.add(new Evaluation(symbol, "ERROR", null, null, null, e.getMessage()));
            }
        }
        return new Result(evaluations, created);
    }

    private Evaluation evaluateOne(Strategy strategy, UserStrategyDefinition def, String symbol,
                                   LocalDate start, LocalDate end, int quantity, String exchange) {
        MarketDataService.LoadResult lr = marketDataService.load(symbol, Timeframe.D1, start, end);
        List<Bar> bars = lr.bars();
        if (bars == null || bars.size() < 2) {
            return new Evaluation(symbol, "NO_DATA", null, null, null, "시세 데이터를 가져오지 못했습니다.");
        }

        int last = bars.size() - 1;
        Bar lastBar = bars.get(last);
        String lastDate = lastBar.timestamp().toLocalDate().toString();

        // 기업가치 규칙(PER 등)도 평가되도록 재무 데이터를 함께 넣는다.
        ValuationLookup valuation = fundamentalDataService.lookupFor(symbol, start, end);

        // 포지션 없음 상태로 평가 → 신규 진입(매수) 신호를 본다.
        Position noPosition = null;
        StrategyContext ctx = new StrategyContext(
                bars, last, noPosition, 1_000_000.0, 1_000_000.0,
                new IndicatorService(), false, valuation);

        StrategySignal ss = strategy.getSignal(ctx);
        Signal sig = ss != null ? ss.signal() : Signal.HOLD;

        if (sig != Signal.BUY) {
            return new Evaluation(symbol, sig.name(), lastBar.close(), lastDate, null,
                    "매수 신호가 없어 제안을 만들지 않았습니다.");
        }

        String reason = String.format("전략 '%s' 매수 신호 (%s 종가 %.2f)", def.name(), lastDate, lastBar.close());
        OrderProposal p = proposalService.create(symbol, exchange, OrderSide.BUY,
                quantity, lastBar.close(), reason);

        return new Evaluation(symbol, "BUY", lastBar.close(), lastDate, p.id(),
                "주문 제안을 만들었습니다. 승인해야 전송됩니다.");
    }
}
