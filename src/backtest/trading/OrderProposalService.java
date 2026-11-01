package backtest.trading;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 주문 제안의 생성·승인·거부를 관리한다.
 *
 * <h2>★ 이 경로는 내려갔다 (D-021). 주문 집행은 파이썬 집행기가 한다</h2>
 *
 * <p>제안 생성·조회·거부는 그대로 돌지만 <b>전송({@link #approve})은 막혀 있다.</b>
 * 코드를 지우지 않은 이유는 되돌릴 수 있게 하기 위해서다.
 *
 * <p><b>왜 막았나</b> — 같은 KIS 계좌에 주문을 낼 수 있는 시스템이 둘이 되면, 서로의
 * 포지션을 모르는 채로 움직인다. 한쪽이 100주를 들고 있는 것을 다른 쪽이 모르고 매도
 * 신호를 내면 없는 물량을 판다. 두 시스템 각자의 안전장치는 이 상황을 못 막는다 —
 * 각자는 자기 기준으로 옳게 동작하기 때문이다.
 *
 * <p>그래서 주문 경로를 <b>하나로</b> 정했다. 역할 분담(전략 탐색은 자바, 집행은 파이썬)
 * 대로 집행기가 그 하나다. 집행기에는 게이트 8개와 킬스위치가 있고, 세션 감독자가
 * 붙어 있다.
 *
 * <p>정말로 되돌리려면 {@code kis.trading.retired=false} 를 명시해야 한다. 그때는
 * <b>양쪽을 동시에 켜지 않을 책임이 사람에게 있다.</b>
 */
@Service
public class OrderProposalService {

    private static final Logger log = LoggerFactory.getLogger(OrderProposalService.class);

    private final KisTradingClient tradingClient;

    /** 1회 주문 금액 상한. 초과 제안은 승인이 거부된다. */
    @Value("${kis.trading.max-order-amount:1000000}")
    private double maxOrderAmount;

    /**
     * ★ 자바 실매매 경로를 내렸는가 (기본 true).
     *
     * <p>기본값이 "내려감" 인 것이 핵심이다. 설정을 잊은 상태가 <b>안전한 쪽</b>이어야 한다.
     */
    @Value("${kis.trading.retired:true}")
    private boolean retired = true;

    private final Map<String, OrderProposal> proposals = new ConcurrentHashMap<>();

    public OrderProposalService(KisTradingClient tradingClient) {
        this.tradingClient = tradingClient;
    }

    /**
     * 주문 제안 생성. 부수효과 없음 — 주문은 전송되지 않는다.
     */
    public OrderProposal create(String symbol, String exchange, OrderSide side,
                                int quantity, double limitPrice, String reason) {
        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException("종목코드가 필요합니다.");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("주문수량은 1 이상이어야 합니다.");
        }
        if (limitPrice < 0) {
            throw new IllegalArgumentException("주문가격은 0 이상이어야 합니다.");
        }
        OrderProposal p = new OrderProposal(UUID.randomUUID().toString(),
                symbol.trim().toUpperCase(),
                exchange != null && !exchange.isBlank() ? exchange.trim().toUpperCase() : "NASD",
                side, quantity, limitPrice, reason);
        proposals.put(p.id(), p);
        log.info("[Trading] 주문 제안 생성 (미전송): {} {} {}주 @ {} — {}",
                side, p.symbol(), quantity, limitPrice, reason);
        return p;
    }

    public List<OrderProposal> findAll() {
        List<OrderProposal> out = new ArrayList<>(proposals.values());
        out.sort(Comparator.comparing(OrderProposal::createdAt).reversed());
        return out;
    }

    public List<OrderProposal> findPending() {
        return findAll().stream().filter(OrderProposal::isPending).toList();
    }

    public Optional<OrderProposal> findById(String id) {
        return Optional.ofNullable(proposals.get(id));
    }

    /**
     * 사용자 승인 → 실제 주문 전송.
     *
     * 승인은 PENDING 상태에서만 가능하며, 금액 상한을 넘으면 거부된다.
     */
    public synchronized OrderProposal approve(String id) {
        OrderProposal p = proposals.get(id);
        if (p == null) {
            throw new IllegalArgumentException("주문 제안을 찾을 수 없습니다: " + id);
        }
        if (!p.isPending()) {
            throw new IllegalStateException("이미 처리된 제안입니다 (현재 상태: " + p.status() + ")");
        }

        // ★ 금액 한도보다 **먼저** 본다. 이 경로는 한도 안이라도 나가지 않는다.
        if (retired) {
            String msg = "자바 실매매 경로는 내려갔다 (D-021). 주문 집행은 파이썬 집행기가 한다 — "
                    + "같은 계좌에 주문을 내는 시스템이 둘이면 서로의 포지션을 모른 채 움직인다. "
                    + "집행 탭에서 전략을 집행기로 보낸 뒤, 집행기 화면에서 자동매매를 시작할 것.";
            p.markRejected(msg);
            log.warn("[Trading] 내려간 경로로 승인 시도 — 전송하지 않는다: {} {}", p.side(), p.symbol());
            return p;
        }

        double amount = p.estimatedAmount();
        if (amount > maxOrderAmount) {
            String msg = String.format(
                    "1회 주문 한도를 초과했습니다 (예상 %.2f > 한도 %.2f). kis.trading.max-order-amount 확인",
                    amount, maxOrderAmount);
            p.markRejected(msg);
            log.warn("[Trading] 한도 초과로 승인 거부: {}", msg);
            return p;
        }

        p.markApproved();
        KisTradingClient.SubmitResult r = tradingClient.submit(p);
        if (r.success()) {
            p.markSubmitted(r.orderNo(), r.message());
        } else {
            p.markFailed(r.message());
        }
        return p;
    }

    /** 사용자 거부. 주문은 전송되지 않는다. */
    public synchronized OrderProposal reject(String id) {
        OrderProposal p = proposals.get(id);
        if (p == null) {
            throw new IllegalArgumentException("주문 제안을 찾을 수 없습니다: " + id);
        }
        if (!p.isPending()) {
            throw new IllegalStateException("이미 처리된 제안입니다 (현재 상태: " + p.status() + ")");
        }
        p.markRejected("사용자가 거부함");
        return p;
    }

    public double maxOrderAmount() {
        return maxOrderAmount;
    }
}
