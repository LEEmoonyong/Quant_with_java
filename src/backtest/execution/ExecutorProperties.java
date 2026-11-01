package backtest.execution;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 파이썬 집행기(quant-us) 연결 설정.
 *
 * <p>값은 전부 환경변수에서 온다. 토큰을 파일에 적으면 제출용 zip 에 섞여 나간다.
 *
 * <pre>
 * (PowerShell)
 *   $env:QUS_EXECUTOR_URL   = "http://127.0.0.1:8765"
 *   $env:QUS_EXECUTOR_TOKEN = "&lt;파이썬 .env 의 QUS_API_TOKEN 과 같은 값&gt;"
 * </pre>
 *
 * <p><b>기본 URL 이 루프백인 것은 의도다.</b> 집행기는 계좌 잔고와 주문이 보이는
 * 화면이라 밖으로 열지 않는다. 다른 기계에 있다면 그 사이는 SSH 터널로 잇는다.
 */
@Component
@ConfigurationProperties(prefix = "qus.executor")
public class ExecutorProperties {

    /** 집행기 주소. 끝의 슬래시는 붙이든 말든 상관없다. */
    private String url = "http://127.0.0.1:8765";

    /** 집행기 {@code QUS_API_TOKEN} 과 같은 값. 비어 있으면 헤더를 붙이지 않는다. */
    private String token = "";

    /** 한 요청의 상한(ms). 화면이 집행기를 기다리다 멈추면 안 된다. */
    private int timeoutMs = 10_000;

    /** false 면 집행 기능 전체가 꺼진다. 자바만 쓰는 사람도 있다. */
    private boolean enabled = true;

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(int timeoutMs) {
        this.timeoutMs = timeoutMs;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** 끝 슬래시를 떼어 경로를 이어붙일 수 있게 한다. */
    public String baseUrl() {
        String u = url == null ? "" : url.trim();
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    public boolean hasToken() {
        return token != null && !token.isBlank();
    }
}
