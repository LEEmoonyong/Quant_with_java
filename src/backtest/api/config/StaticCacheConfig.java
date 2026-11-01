package backtest.api.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 정적 자원 캐시 정책.
 *
 * <h2>왜 필요한가 (실측 2026-08-14)</h2>
 *
 * <p>배포본을 새로 올렸는데 화면이 <b>스타일 없이</b> 떴다. 원인은 브라우저가 옛
 * {@code index.html} 을 캐시하고 있었던 것이다 — 거기 적힌 옛 CSS 파일명은 새 빌드에
 * 없으므로 요청이 실패하고, JS 는 캐시에서 살아 남아 <b>내용은 나오는데 스타일만 없는</b>
 * 상태가 된다. 배포할 때마다 "강력 새로고침 하세요"를 반복해야 하는 문제이기도 하다.
 *
 * <h2>둘의 캐시 정책이 정반대여야 한다</h2>
 *
 * <ul>
 *   <li>{@code /assets/*} — 파일명에 <b>내용 해시</b>가 들어 있다(`index-d-edoXai.js`).
 *       내용이 바뀌면 이름이 바뀌므로 <b>영원히 캐시해도 안전</b>하다.
 *   <li>{@code index.html} — 이름이 고정이고 <b>어떤 해시를 가리키는지</b>를 담고 있다.
 *       이것이 캐시되면 새 배포가 보이지 않는다. <b>절대 캐시하지 않는다.</b>
 * </ul>
 *
 * <p>헤더를 응답이 커밋되기 전에 걸어야 하므로 경로로 미리 판단한다.
 */
@Component
public class StaticCacheConfig extends OncePerRequestFilter {

    /** 1년. 해시가 붙은 파일이라 내용이 바뀌면 이름이 바뀐다. */
    private static final String IMMUTABLE = "public, max-age=31536000, immutable";

    /** SPA 진입 문서. 캐시하면 새 배포가 안 보인다. */
    private static final String NO_STORE = "no-store, no-cache, must-revalidate";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (path.startsWith("/assets/")) {
            response.setHeader("Cache-Control", IMMUTABLE);
        } else if (!path.startsWith("/api/")) {
            // SPA 라우트(`/`, `/trading`, `/desk` …)와 index.html. API 응답은 건드리지 않는다
            // — 그쪽은 캐시 대상이 아니고, 헤더를 덧씌우면 의도를 흐린다.
            response.setHeader("Cache-Control", NO_STORE);
        }
        chain.doFilter(request, response);
    }
}
