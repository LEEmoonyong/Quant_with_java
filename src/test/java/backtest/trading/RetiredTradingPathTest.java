package backtest.trading;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 자바 실매매 경로가 내려갔는지 검증한다 (D-021).
 *
 * <p>확인하려는 것은 "거부되는가"가 아니라 <b>증권사로 전송되지 않는가</b>다.
 * 상태만 REJECTED 로 바뀌고 그 전에 주문이 나갔다면 아무것도 막지 못한 것이다.
 */
class RetiredTradingPathTest {

    private static OrderProposalService service(KisTradingClient client, boolean retired) {
        OrderProposalService svc = new OrderProposalService(client);
        ReflectionTestUtils.setField(svc, "maxOrderAmount", 1_000_000.0);
        ReflectionTestUtils.setField(svc, "retired", retired);
        return svc;
    }

    @Test
    @DisplayName("★ 승인해도 증권사로 전송되지 않는다")
    void 승인해도_전송하지_않는다() {
        KisTradingClient client = mock(KisTradingClient.class);
        OrderProposalService svc = service(client, true);

        OrderProposal p = svc.create("AAPL", "NASD", OrderSide.BUY, 1, 100.0, "테스트");
        OrderProposal after = svc.approve(p.id());

        verify(client, never()).submit(any());
        assertEquals(ProposalStatus.REJECTED, after.status());
    }

    @Test
    @DisplayName("왜 막혔는지와 어디로 가야 하는지를 알려준다")
    void 이유와_대안을_알려준다() {
        OrderProposalService svc = service(mock(KisTradingClient.class), true);

        OrderProposal p = svc.create("AAPL", "NASD", OrderSide.BUY, 1, 100.0, "테스트");
        String message = svc.approve(p.id()).resultMessage();

        assertTrue(message.contains("파이썬 집행기"), message);
        assertTrue(message.contains("D-021"), message);
    }

    @Test
    @DisplayName("금액 한도 안이라도 막힌다 — 한도보다 먼저 본다")
    void 한도_안이라도_막힌다() {
        KisTradingClient client = mock(KisTradingClient.class);
        OrderProposalService svc = service(client, true);

        // 한도(1,000,000)의 1/10 밖에 안 되는 작은 주문.
        OrderProposal p = svc.create("AAPL", "NASD", OrderSide.BUY, 1, 100.0, "작은 주문");
        String message = svc.approve(p.id()).resultMessage();

        verify(client, never()).submit(any());
        assertNotEquals(true, message.contains("한도"), "한도 때문에 막힌 것이 아니다: " + message);
    }

    @Test
    @DisplayName("제안 생성·거부는 그대로 된다 — 전송만 막았다")
    void 제안과_거부는_그대로다() {
        OrderProposalService svc = service(mock(KisTradingClient.class), true);

        OrderProposal p = svc.create("AAPL", "NASD", OrderSide.BUY, 1, 100.0, "테스트");
        assertTrue(p.isPending());
        assertEquals(1, svc.findPending().size());

        assertEquals(ProposalStatus.REJECTED, svc.reject(p.id()).status());
    }
}
