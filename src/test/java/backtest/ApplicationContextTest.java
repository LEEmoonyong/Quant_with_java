package backtest;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 앱이 실제로 뜨는지 본다.
 *
 * <p><b>왜 필요한가</b> — 단위 테스트는 클래스를 직접 만들어 쓰기 때문에 Spring 이 빈을
 * 조립하지 못하는 고장을 못 잡는다. 실제로 놓친 적이 있다: {@code FundamentalDataService} 에
 * 테스트용 생성자를 하나 더 넣었더니 Spring 이 어느 생성자를 쓸지 몰라
 * <b>앱이 아예 시작되지 않았는데</b> 단위 테스트는 전부 통과했다.
 *
 * <p>이 테스트는 컨텍스트를 통째로 띄우므로 그런 조립 실패를 바로 잡아낸다.
 * 외부 API 키가 없어도 떠야 한다(없으면 경고만 남기고 기능이 꺼지는 설계다).
 */
@SpringBootTest
class ApplicationContextTest {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("스프링 컨텍스트가 뜬다 (빈 조립 실패를 잡는다)")
    void contextLoads() {
        assertNotNull(context, "컨텍스트가 만들어져야 한다");
        assertTrue(context.getBeanDefinitionCount() > 0);
    }

    @Test
    @DisplayName("생성자가 둘인 서비스도 주입된다")
    void servicesWithMultipleConstructorsAreInjectable() {
        // 생성자를 추가할 때 @Autowired 를 빠뜨리면 여기서 걸린다.
        assertNotNull(context.getBean(backtest.service.FundamentalDataService.class));
        assertNotNull(context.getBean(backtest.service.MarketDataService.class));
    }

    @Test
    @DisplayName("전략 컨트롤러가 등록돼 있다 (파이썬용 규칙 복사 엔드포인트 포함)")
    void strategyControllerIsRegistered() {
        assertNotNull(context.getBean(backtest.api.controller.StrategyController.class));
    }
}
