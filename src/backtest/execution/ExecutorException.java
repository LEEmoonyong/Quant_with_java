package backtest.execution;

/**
 * 집행기 호출 실패.
 *
 * <p>두 가지를 <b>구분해서</b> 던진다. 화면이 해야 할 말이 다르기 때문이다:
 *
 * <ul>
 *   <li>{@link Unavailable} — 집행기에 닿지 못했다. "파이썬 대시보드를 켜라"가 답이다.
 *   <li>{@link Rejected} — 닿았는데 거절당했다. 저쪽이 이유를 알고 있으므로
 *       <b>그 문구를 그대로</b> 올린다. 자바가 다시 쓰면 원인이 흐려진다.
 * </ul>
 */
public class ExecutorException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    protected ExecutorException(String message, Throwable cause) {
        super(message, cause);
    }

    /** 연결 실패·타임아웃. 집행기가 꺼져 있거나 주소가 틀렸다. */
    public static class Unavailable extends ExecutorException {
        private static final long serialVersionUID = 1L;

        public Unavailable(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** 집행기가 2xx 가 아닌 답을 줬다. {@link #status()} 와 본문을 그대로 들고 있다. */
    public static class Rejected extends ExecutorException {
        private static final long serialVersionUID = 1L;

        private final int status;
        private final String body;

        public Rejected(int status, String message, String body) {
            super(message, null);
            this.status = status;
            this.body = body;
        }

        public int status() {
            return status;
        }

        public String body() {
            return body;
        }
    }
}
