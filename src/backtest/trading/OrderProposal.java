package backtest.trading;

import java.time.LocalDateTime;

/**
 * 주문 제안. 전략이 낸 신호를 사람이 검토할 수 있는 형태로 담아둔다.
 *
 * 중요: 이 객체가 만들어진다고 주문이 나가지 않는다.
 * {@link ProposalStatus#PENDING} 상태에서는 아무 부수효과가 없으며,
 * 사용자가 명시적으로 승인해야만 증권사로 전송된다.
 */
public class OrderProposal {

    private final String id;
    private final String symbol;
    private final String exchange;
    private final OrderSide side;
    private final int quantity;
    /** 지정가. 0이면 시장가 */
    private final double limitPrice;
    private final String reason;
    private final LocalDateTime createdAt;

    private ProposalStatus status;
    private String resultMessage;
    private String brokerOrderNo;
    private LocalDateTime decidedAt;

    public OrderProposal(String id, String symbol, String exchange, OrderSide side,
                         int quantity, double limitPrice, String reason) {
        this.id = id;
        this.symbol = symbol;
        this.exchange = exchange;
        this.side = side;
        this.quantity = quantity;
        this.limitPrice = limitPrice;
        this.reason = reason;
        this.createdAt = LocalDateTime.now();
        this.status = ProposalStatus.PENDING;
    }

    /** 예상 주문 금액. 시장가(limitPrice=0)면 계산 불가로 0을 반환한다. */
    public double estimatedAmount() {
        return limitPrice > 0 ? limitPrice * quantity : 0;
    }

    public boolean isPending() {
        return status == ProposalStatus.PENDING;
    }

    void markApproved() {
        this.status = ProposalStatus.APPROVED;
        this.decidedAt = LocalDateTime.now();
    }

    void markRejected(String message) {
        this.status = ProposalStatus.REJECTED;
        this.resultMessage = message;
        this.decidedAt = LocalDateTime.now();
    }

    void markSubmitted(String brokerOrderNo, String message) {
        this.status = ProposalStatus.SUBMITTED;
        this.brokerOrderNo = brokerOrderNo;
        this.resultMessage = message;
    }

    void markFailed(String message) {
        this.status = ProposalStatus.FAILED;
        this.resultMessage = message;
    }

    public String id() { return id; }
    public String symbol() { return symbol; }
    public String exchange() { return exchange; }
    public OrderSide side() { return side; }
    public int quantity() { return quantity; }
    public double limitPrice() { return limitPrice; }
    public String reason() { return reason; }
    public LocalDateTime createdAt() { return createdAt; }
    public ProposalStatus status() { return status; }
    public String resultMessage() { return resultMessage; }
    public String brokerOrderNo() { return brokerOrderNo; }
    public LocalDateTime decidedAt() { return decidedAt; }
}
