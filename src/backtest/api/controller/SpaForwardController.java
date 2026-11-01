package backtest.api.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * SPA(React) 라우트 포워딩.
 * 브라우저에서 /signals, /backtest 같은 클라이언트 라우트로 직접 접근하거나 새로고침해도
 * index.html을 반환하여 React Router가 처리하도록 한다. (/api/** REST 엔드포인트와 정적 리소스는 영향 없음)
 */
@Controller
public class SpaForwardController {

    @GetMapping({
            "/",
            "/portfolio",
            "/strategies",
            "/builder",
            "/backtest",
            "/compare",
            "/signals",
            "/signal-builder",
            "/signal-scanner",
            "/model",
            "/model-compare",
            "/trading",
            "/execution",
            "/desk",
            "/home"
    })
    public String forwardToIndex() {
        return "forward:/index.html";
    }
}
