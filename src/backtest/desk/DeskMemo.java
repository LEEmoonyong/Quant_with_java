package backtest.desk;

import java.time.Instant;
import java.util.List;

/**
 * 한 팀이 남긴 검토 기록.
 *
 * <h2>결론만 남기지 않는다</h2>
 *
 * <p>{@code verdict} 만 저장하면 화면에는 "리스크 통과"만 뜬다. 그러면 CIO 는 <b>무엇을 근거로
 * 통과시켰는지 모른 채</b> 결재하게 되고, 나중에 손실이 났을 때 어디서 틀렸는지도 찾을 수 없다.
 * 그래서 {@code body}(주장 전문)와 {@code concerns}(스스로 밝힌 약점)를 함께 남긴다.
 *
 * <p>특히 {@code concerns} 는 비어 있으면 안 되는 값에 가깝다 — 걱정거리가 하나도 없다는
 * 검토는 검토를 안 한 것과 구분되지 않는다.
 *
 * @param actor    누가 썼나
 * @param verdict  판정
 * @param summary  한 줄 요약. 목록 화면에 뜬다
 * @param body     주장 전문. <b>이것이 사람이 실제로 읽을 것</b>
 * @param concerns 스스로 밝힌 약점·불확실성
 * @param createdAt 작성 시각
 */
public record DeskMemo(
        DeskActor actor,
        Verdict verdict,
        String summary,
        String body,
        List<String> concerns,
        Instant createdAt
) {

    public enum Verdict {
        /** 다음 단계로 올린다. */
        ADVANCE,
        /** 여기서 멈춘다. */
        REJECT,
        /** 판단을 보류한다 — 정보가 더 필요하다. 단계는 그대로다. */
        HOLD
    }

    public DeskMemo {
        concerns = concerns != null ? List.copyOf(concerns) : List.of();
        createdAt = createdAt != null ? createdAt : Instant.now();
        summary = summary != null ? summary : "";
        body = body != null ? body : "";
    }

    public static DeskMemo of(DeskActor actor, Verdict verdict, String summary, String body,
                              List<String> concerns) {
        return new DeskMemo(actor, verdict, summary, body, concerns, Instant.now());
    }
}
