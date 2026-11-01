package backtest.desk;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 에이전트 한 번 돌리기 — 시스템 프롬프트 + 읽기 전용 컨텍스트 → <b>스키마가 강제된 JSON</b>.
 *
 * <h2>왜 구조화 출력을 쓰나</h2>
 *
 * <p>에이전트의 답이 산문이면 결재선이 사람의 독해에 의존하게 된다. 스키마를 강제하면
 * "통과/기각"과 "왜"가 <b>기계가 읽을 수 있는 자리</b>에 들어오고, 상태 기계가 그걸로
 * 판정할 수 있다. 파싱 실패를 재시도로 때우는 코드도 필요 없어진다.
 *
 * <h2>★ 에이전트에게 도구를 주지 않는다</h2>
 *
 * <p>이 실행기는 {@code tools} 를 넘기지 않는다. 에이전트는 <b>우리가 넣어 준 컨텍스트만</b>
 * 보고 답한다. 도구를 주면 무엇을 부를지 프롬프트가 정하게 되고, 그 순간 "에이전트가 주문을
 * 낼 수 있는가"의 답이 프롬프트에 달리게 된다. 필요한 자료(백테스트 결과·포트폴리오)는
 * 호출부가 미리 모아서 문자열로 넣는다.
 *
 * <h2>거절을 결과처럼 다룬다</h2>
 *
 * <p>안전 분류기가 요청을 거절하면 HTTP 200 에 {@code stop_reason: refusal} 로 온다.
 * {@code content} 를 먼저 읽으면 빈 목록에서 터지므로 정지 사유를 먼저 본다.
 */
@Service
public class ClaudeAgentRunner {

    private static final Logger log = LoggerFactory.getLogger(ClaudeAgentRunner.class);

    private final DeskProperties props;
    private final ObjectMapper mapper = new ObjectMapper();

    /** 처음 쓸 때 만든다. 키가 없는 환경에서 앱이 뜨는 것을 막지 않으려는 것이다. */
    private volatile AnthropicClient client;

    public ClaudeAgentRunner(DeskProperties props) {
        this.props = props;
    }

    /** 에이전트 호출이 실패했을 때. 화면이 사람 말로 보여 줄 문구를 들고 있다. */
    public static class AgentFailed extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public AgentFailed(String message) {
            super(message);
        }

        public AgentFailed(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * 한 번 돌린다.
     *
     * @param systemPrompt 역할과 판단 기준
     * @param context      읽기 전용 자료 (아이디어·백테스트 결과·포트폴리오 등)
     * @param schema       응답이 반드시 맞춰야 하는 JSON 스키마
     * @return 스키마를 만족하는 JSON
     */
    public JsonNode run(String systemPrompt, String context, Map<String, Object> schema) {
        if (!props.isEnabled()) {
            throw new AgentFailed("AI 데스크가 꺼져 있다 (desk.enabled=false)");
        }
        if (!props.hasApiKey()) {
            throw new AgentFailed(
                    "ANTHROPIC_API_KEY 가 없다. 환경변수로 넣을 것: "
                            + "(PowerShell) $env:ANTHROPIC_API_KEY = \"sk-ant-...\"");
        }

        MessageCreateParams params = MessageCreateParams.builder()
                .model(props.getModel())
                .maxTokens(props.getMaxTokens())
                .system(systemPrompt)
                .addUserMessage(context)
                .outputConfig(OutputConfig.builder()
                        .format(JsonOutputFormat.builder()
                                .type(JsonValue.from("json_schema"))
                                .schema(JsonOutputFormat.Schema.builder()
                                        .additionalProperties(toJsonValues(schema))
                                        .build())
                                .build())
                        .build())
                .build();

        Message message;
        try {
            message = client().messages().create(params);
        } catch (RuntimeException e) {
            throw new AgentFailed("에이전트 호출이 실패했다: " + e.getMessage(), e);
        }

        // ★ 정지 사유를 content 보다 먼저 본다.
        StopReason stop = message.stopReason().orElse(null);
        if (StopReason.REFUSAL.equals(stop)) {
            throw new AgentFailed(
                    "안전 분류기가 이 요청을 거절했다. 아이디어의 문구를 확인할 것 "
                            + "(종목·전략 이야기인데 거절됐다면 표현을 다듬으면 대개 통과한다)");
        }
        if (StopReason.MAX_TOKENS.equals(stop)) {
            throw new AgentFailed(
                    "응답이 길이 상한에서 잘렸다 (desk.max-tokens=" + props.getMaxTokens() + "). "
                            + "상한을 올리거나 컨텍스트를 줄일 것");
        }

        String text = firstText(message);
        if (text == null || text.isBlank()) {
            throw new AgentFailed("에이전트가 빈 응답을 돌려줬다 (정지 사유: " + stop + ")");
        }
        try {
            return mapper.readTree(text);
        } catch (Exception e) {
            // 스키마를 강제했으므로 여기 오면 배선이 어긋난 것이다.
            log.warn("에이전트 응답이 JSON 이 아니다: {}", text.substring(0, Math.min(300, text.length())));
            throw new AgentFailed("에이전트 응답을 JSON 으로 읽지 못했다: " + e.getMessage(), e);
        }
    }

    // ---------------------------------------------------------------- 내부

    private AnthropicClient client() {
        AnthropicClient local = client;
        if (local == null) {
            synchronized (this) {
                local = client;
                if (local == null) {
                    // 키는 SDK 가 환경변수에서 직접 읽는다 (DeskProperties 주석 참고).
                    client = local = AnthropicOkHttpClient.fromEnv();
                }
            }
        }
        return local;
    }

    private String firstText(Message message) {
        for (ContentBlock block : message.content()) {
            if (block.isText()) {
                return block.asText().text();
            }
        }
        return null;
    }

    private Map<String, JsonValue> toJsonValues(Map<String, Object> schema) {
        return schema.entrySet().stream().collect(
                java.util.stream.Collectors.toMap(Map.Entry::getKey, e -> JsonValue.from(e.getValue())));
    }
}
