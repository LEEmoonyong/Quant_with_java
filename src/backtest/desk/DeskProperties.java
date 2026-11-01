package backtest.desk;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * AI 데스크 설정.
 *
 * <p><b>API 키는 여기 없다.</b> Anthropic SDK 가 환경변수 {@code ANTHROPIC_API_KEY} 에서
 * 직접 읽는다 — 키가 설정 객체를 거치면 로그·디버그 출력·제출용 zip 어디로든 샐 자리가 늘어난다.
 *
 * <pre>
 * (PowerShell) $env:ANTHROPIC_API_KEY = "sk-ant-..."
 * </pre>
 *
 * <p>키가 없으면 <b>데스크 기능만 꺼지고 앱은 그대로 뜬다.</b> 백테스트하러 온 사람이
 * AI 키 때문에 앱을 못 켜는 상황을 만들지 않는다.
 */
@Component
@ConfigurationProperties(prefix = "desk")
public class DeskProperties {

    /** 에이전트가 쓸 모델. */
    private String model = "claude-opus-5";

    /** 한 응답의 상한. 검토 메모는 길어야 몇 천 토큰이다. */
    private long maxTokens = 16000;

    /** false 면 데스크 전체가 꺼진다 (키가 있어도). */
    private boolean enabled = true;

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public long getMaxTokens() {
        return maxTokens;
    }

    public void setMaxTokens(long maxTokens) {
        this.maxTokens = maxTokens;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** SDK 가 읽는 환경변수가 실제로 있는가. 화면이 "키를 넣으라"고 말할 근거다. */
    public boolean hasApiKey() {
        String key = System.getenv("ANTHROPIC_API_KEY");
        return key != null && !key.isBlank();
    }

    public boolean isUsable() {
        return enabled && hasApiKey();
    }
}
