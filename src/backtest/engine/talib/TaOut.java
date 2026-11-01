package backtest.engine.talib;

/**
 * 출력이 2개 이상인 TA-Lib 함수의 반환 타입.
 *
 * <p>레코드 컴포넌트 이름과 <b>순서</b>를 파이썬 {@code talib} 의 출력 이름/순서와 맞췄다.
 * 파이썬에서 {@code macd, macdsignal, macdhist = talib.MACD(...)} 로 받는 것과
 * 자바에서 {@code var r = Ta.MACD(...); r.macd()} 가 같은 것을 가리킨다.
 */
public final class TaOut {

    private TaOut() {
    }

    public record Bands(double[] upperband, double[] middleband, double[] lowerband) {}

    public record Aroon(double[] aroondown, double[] aroonup) {}

    public record Phasor(double[] inphase, double[] quadrature) {}

    public record Sine(double[] sine, double[] leadsine) {}

    public record Macd(double[] macd, double[] macdsignal, double[] macdhist) {}

    public record Mama(double[] mama, double[] fama) {}

    public record MinMax(double[] min, double[] max) {}

    public record MinMaxIndex(int[] minidx, int[] maxidx) {}

    public record Stoch(double[] slowk, double[] slowd) {}

    public record StochF(double[] fastk, double[] fastd) {}
}
