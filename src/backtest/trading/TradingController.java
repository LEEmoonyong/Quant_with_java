package backtest.trading;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 실매매 연동 API.
 *
 * 주의: 주문은 {@code POST /proposals}로 "제안"만 만들어지고 전송되지 않는다.
 * 실제 전송은 사용자가 {@code POST /proposals/{id}/approve}를 호출할 때만 일어난다.
 */
@RestController
@RequestMapping("/api/trading")
public class TradingController {

    private final OrderProposalService proposalService;
    private final KisTradingClient tradingClient;
    private final backtest.api.service.StrategyProposalService strategyProposalService;
    private final AutoTradeRegistry autoTradeRegistry;

    public TradingController(OrderProposalService proposalService,
                             KisTradingClient tradingClient,
                             backtest.api.service.StrategyProposalService strategyProposalService,
                             AutoTradeRegistry autoTradeRegistry) {
        this.proposalService = proposalService;
        this.tradingClient = tradingClient;
        this.strategyProposalService = strategyProposalService;
        this.autoTradeRegistry = autoTradeRegistry;
    }

    // ─── 종목별 자동매매 on/off ────────────────────────────────

    @GetMapping("/auto-trade")
    public Map<String, Map<String, Object>> autoTradeState() {
        return autoTradeRegistry.snapshot();
    }

    public record AutoTradeRequest(String symbol, Boolean enabled, String strategyId) {}

    @PostMapping("/auto-trade")
    public Map<String, Map<String, Object>> setAutoTrade(@RequestBody AutoTradeRequest req) {
        if (req.symbol() == null || req.symbol().isBlank()) {
            throw new IllegalArgumentException("symbol이 필요합니다.");
        }
        autoTradeRegistry.setEnabled(req.symbol(), Boolean.TRUE.equals(req.enabled()), req.strategyId());
        return autoTradeRegistry.snapshot();
    }

    /**
     * 체결(전송 완료)된 주문 내역. 차트 마커와 캘린더 실적에 사용한다.
     */
    @GetMapping("/executions")
    public List<Map<String, Object>> executions(
            @RequestParam(required = false) String symbol) {
        return proposalService.findAll().stream()
                .filter(p -> p.status() == ProposalStatus.SUBMITTED)
                .filter(p -> symbol == null || symbol.isBlank()
                        || p.symbol().equalsIgnoreCase(symbol.trim()))
                .map(TradingController::toDto)
                .toList();
    }

    /** 실매매 설정 상태. UI가 경고를 띄우는 데 사용한다. */
    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("configured", tradingClient.isConfigured());
        m.put("env", tradingClient.envName());
        m.put("isReal", tradingClient.isReal());
        m.put("tradingEnabled", tradingClient.isTradingEnabled());
        m.put("maxOrderAmount", proposalService.maxOrderAmount());
        m.put("pendingCount", proposalService.findPending().size());
        return m;
    }

    /** 잔고 조회 (읽기 전용) */
    @GetMapping("/balance")
    public List<KisTradingClient.Holding> balance(
            @RequestParam(required = false, defaultValue = "NASD") String exchange) {
        return tradingClient.fetchBalance(exchange);
    }

    public record CreateProposalRequest(
            String symbol, String exchange, String side,
            Integer quantity, Double limitPrice, String reason) {}

    /** 주문 제안 생성. 전송되지 않는다. */
    @PostMapping("/proposals")
    public ResponseEntity<Map<String, Object>> create(@RequestBody CreateProposalRequest req) {
        OrderSide side;
        try {
            side = OrderSide.valueOf(req.side() != null ? req.side().trim().toUpperCase() : "");
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("side는 BUY 또는 SELL 이어야 합니다.");
        }
        OrderProposal p = proposalService.create(
                req.symbol(), req.exchange(), side,
                req.quantity() != null ? req.quantity() : 0,
                req.limitPrice() != null ? req.limitPrice() : 0,
                req.reason());
        return ResponseEntity.ok(toDto(p));
    }

    public record FromStrategyRequest(
            String strategyId, List<String> symbols, Integer quantity, String exchange) {}

    /**
     * 저장된 전략을 최근 시세에 적용해 매수 신호가 난 종목의 주문 제안을 만든다.
     * 제안만 생성되며 전송되지 않는다 — 승인은 별도로 해야 한다.
     */
    @PostMapping("/proposals/from-strategy")
    public Map<String, Object> fromStrategy(@RequestBody FromStrategyRequest req) {
        if (req.strategyId() == null || req.strategyId().isBlank()) {
            throw new IllegalArgumentException("strategyId가 필요합니다.");
        }
        var result = strategyProposalService.generate(
                req.strategyId(),
                req.symbols(),
                req.quantity() != null ? req.quantity() : 1,
                req.exchange() != null && !req.exchange().isBlank() ? req.exchange() : "NASD");

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("proposalCount", result.proposalCount());
        m.put("evaluations", result.evaluations());
        return m;
    }

    @GetMapping("/proposals")
    public List<Map<String, Object>> list(
            @RequestParam(required = false, defaultValue = "false") boolean pendingOnly) {
        List<OrderProposal> src = pendingOnly ? proposalService.findPending() : proposalService.findAll();
        return src.stream().map(TradingController::toDto).toList();
    }

    /** 사용자 승인 → 실제 주문 전송 */
    @PostMapping("/proposals/{id}/approve")
    public Map<String, Object> approve(@PathVariable String id) {
        return toDto(proposalService.approve(id));
    }

    @PostMapping("/proposals/{id}/reject")
    public Map<String, Object> reject(@PathVariable String id) {
        return toDto(proposalService.reject(id));
    }

    private static Map<String, Object> toDto(OrderProposal p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id());
        m.put("symbol", p.symbol());
        m.put("exchange", p.exchange());
        m.put("side", p.side().name());
        m.put("quantity", p.quantity());
        m.put("limitPrice", p.limitPrice());
        m.put("estimatedAmount", p.estimatedAmount());
        m.put("reason", p.reason());
        m.put("status", p.status().name());
        m.put("resultMessage", p.resultMessage());
        m.put("brokerOrderNo", p.brokerOrderNo());
        m.put("createdAt", p.createdAt());
        m.put("decidedAt", p.decidedAt());
        return m;
    }
}
