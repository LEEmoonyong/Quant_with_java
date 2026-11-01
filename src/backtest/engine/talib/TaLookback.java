package backtest.engine.talib;

/**
 * 함수별 워밍업 길이(lookback).
 *
 * <p>파이썬은 TA-Lib 의 lookback 을 그대로 써서 "지표가 유효해지는 시점"을 정한다.
 * 여기서 하나라도 어긋나면 같은 전략인데 신호가 하루씩 밀린다. 그래서
 * {@code TaLibParityTest} 가 이 표를 TA-Lib 의 실제 lookback 과 전수 대조한다.
 *
 * <p>캔들패턴의 값은 상수다. TA-Lib 이 "직전 N 봉 평균"을 쓰는 설정
 * (BodyLong 10, ShadowVeryShort 10, Near 5 ...) 과 패턴이 보는 봉 수의 합으로 정해진다.
 */
final class TaLookback {

    private TaLookback() {
    }

    private static int p(double[] params, int i, int def) {
        return i < params.length ? (int) params[i] : def;
    }

    private static double d(double[] params, int i, double def) {
        return i < params.length ? params[i] : def;
    }

    /** MA 종류별 lookback. */
    static int ma(int period, int matype) {
        return TaMomentum.maLookback(period, matype);
    }

    static int of(String name, double... a) {
        Integer pattern = patternLookback(name);
        if (pattern != null) return pattern;

        return switch (name) {
            // ---- Overlap
            case "SMA", "EMA", "WMA", "TRIMA", "MIDPOINT", "MIDPRICE" -> p(a, 0, 30) - 1;
            case "DEMA" -> (p(a, 0, 30) - 1) * 2;
            case "TEMA" -> (p(a, 0, 30) - 1) * 3;
            case "KAMA" -> p(a, 0, 30);
            case "T3" -> 6 * (p(a, 0, 5) - 1);
            case "MA" -> ma(p(a, 0, 30), p(a, 1, 0));
            case "BBANDS" -> ma(p(a, 0, 5), p(a, 3, 0));
            case "ACCBANDS" -> p(a, 0, 20) - 1;
            case "SAR", "SAREXT", "TRANGE" -> 1;
            case "MAMA" -> 32;
            case "HT_TRENDLINE", "HT_DCPHASE", "HT_SINE", "HT_TRENDMODE" -> 63;
            case "HT_DCPERIOD", "HT_PHASOR" -> 32;

            // ---- Momentum
            case "ADX" -> 2 * p(a, 0, 14) - 1;
            case "ADXR" -> 3 * p(a, 0, 14) - 2;
            case "DX", "MINUS_DI", "PLUS_DI", "MFI", "RSI", "CMO", "MOM",
                 "ROC", "ROCP", "ROCR", "ROCR100", "AROON", "AROONOSC" -> p(a, 0, 14);
            case "MINUS_DM", "PLUS_DM", "CCI", "WILLR", "IMI" -> p(a, 0, 14) - 1;
            case "BOP" -> 0;
            case "APO", "PPO" -> ma(Math.max(p(a, 0, 12), p(a, 1, 26)), p(a, 2, 0));
            case "MACD" -> {
                int fast = p(a, 0, 12), slow = p(a, 1, 26), signal = p(a, 2, 9);
                if (slow < fast) slow = fast;
                yield (slow - 1) + (signal - 1);
            }
            case "MACDEXT" -> {
                int fast = p(a, 0, 12), fastT = p(a, 1, 0);
                int slow = p(a, 2, 26), slowT = p(a, 3, 0);
                int signal = p(a, 4, 9), signalT = p(a, 5, 0);
                if (slow < fast) {
                    int t = slow; slow = fast; fast = t;
                    int tt = slowT; slowT = fastT; fastT = tt;
                }
                yield Math.max(ma(fast, fastT), ma(slow, slowT)) + ma(signal, signalT);
            }
            case "MACDFIX" -> 26 - 1 + (p(a, 0, 9) - 1);
            case "STOCH" -> (p(a, 0, 5) - 1) + ma(p(a, 1, 3), p(a, 2, 0)) + ma(p(a, 3, 3), p(a, 4, 0));
            case "STOCHF" -> (p(a, 0, 5) - 1) + ma(p(a, 1, 3), p(a, 2, 0));
            case "STOCHRSI" -> p(a, 0, 14) + (p(a, 1, 5) - 1) + ma(p(a, 2, 3), p(a, 3, 0));
            case "TRIX" -> 3 * (p(a, 0, 30) - 1) + 1;
            case "ULTOSC" -> Math.max(p(a, 0, 7), Math.max(p(a, 1, 14), p(a, 2, 28)));

            // ---- Volatility / Volume
            case "ATR", "NATR" -> p(a, 0, 14);
            case "AD", "OBV" -> 0;
            case "ADOSC" -> Math.max(p(a, 0, 3), p(a, 1, 10)) - 1;

            // ---- Price transform
            case "AVGPRICE", "MEDPRICE", "TYPPRICE", "WCLPRICE" -> 0;

            // ---- Statistic
            case "BETA" -> p(a, 0, 5);
            case "CORREL" -> p(a, 0, 30) - 1;
            case "LINEARREG", "LINEARREG_ANGLE", "LINEARREG_INTERCEPT", "LINEARREG_SLOPE",
                 "TSF", "STDDEV", "VAR", "AVGDEV" -> p(a, 0, 14) - 1;

            // ---- Math operators
            case "SUM", "MAX", "MIN", "MAXINDEX", "MININDEX", "MINMAX", "MINMAXINDEX" -> p(a, 0, 30) - 1;
            case "ADD", "SUB", "MULT", "DIV" -> 0;

            // ---- Math transform (전부 0)
            case "ACOS", "ASIN", "ATAN", "CEIL", "COS", "COSH", "EXP", "FLOOR",
                 "LN", "LOG10", "SIN", "SINH", "SQRT", "TAN", "TANH" -> 0;

            default -> throw new IllegalArgumentException("알 수 없는 TA-Lib 함수: " + name);
        };
    }

    private static Integer patternLookback(String name) {
        return switch (name) {
            case "CDL2CROWS" -> 12;
            case "CDL3BLACKCROWS" -> 13;
            case "CDL3INSIDE" -> 12;
            case "CDL3LINESTRIKE" -> 8;
            case "CDL3OUTSIDE" -> 3;
            case "CDL3STARSINSOUTH" -> 12;
            case "CDL3WHITESOLDIERS" -> 12;
            case "CDLABANDONEDBABY" -> 12;
            case "CDLADVANCEBLOCK" -> 12;
            case "CDLBELTHOLD" -> 10;
            case "CDLBREAKAWAY" -> 14;
            case "CDLCLOSINGMARUBOZU" -> 10;
            case "CDLCONCEALBABYSWALL" -> 13;
            case "CDLCOUNTERATTACK" -> 11;
            case "CDLDARKCLOUDCOVER" -> 11;
            case "CDLDOJI" -> 10;
            case "CDLDOJISTAR" -> 11;
            case "CDLDRAGONFLYDOJI" -> 10;
            case "CDLENGULFING" -> 2;
            case "CDLEVENINGDOJISTAR" -> 12;
            case "CDLEVENINGSTAR" -> 12;
            case "CDLGAPSIDESIDEWHITE" -> 7;
            case "CDLGRAVESTONEDOJI" -> 10;
            case "CDLHAMMER" -> 11;
            case "CDLHANGINGMAN" -> 11;
            case "CDLHARAMI" -> 11;
            case "CDLHARAMICROSS" -> 11;
            case "CDLHIGHWAVE" -> 10;
            case "CDLHIKKAKE" -> 5;
            case "CDLHIKKAKEMOD" -> 10;
            case "CDLHOMINGPIGEON" -> 11;
            case "CDLIDENTICAL3CROWS" -> 12;
            case "CDLINNECK" -> 11;
            case "CDLINVERTEDHAMMER" -> 11;
            case "CDLKICKING" -> 11;
            case "CDLKICKINGBYLENGTH" -> 11;
            case "CDLLADDERBOTTOM" -> 14;
            case "CDLLONGLEGGEDDOJI" -> 10;
            case "CDLLONGLINE" -> 10;
            case "CDLMARUBOZU" -> 10;
            case "CDLMATCHINGLOW" -> 6;
            case "CDLMATHOLD" -> 14;
            case "CDLMORNINGDOJISTAR" -> 12;
            case "CDLMORNINGSTAR" -> 12;
            case "CDLONNECK" -> 11;
            case "CDLPIERCING" -> 11;
            case "CDLRICKSHAWMAN" -> 10;
            case "CDLRISEFALL3METHODS" -> 14;
            case "CDLSEPARATINGLINES" -> 11;
            case "CDLSHOOTINGSTAR" -> 11;
            case "CDLSHORTLINE" -> 10;
            case "CDLSPINNINGTOP" -> 10;
            case "CDLSTALLEDPATTERN" -> 12;
            case "CDLSTICKSANDWICH" -> 7;
            case "CDLTAKURI" -> 10;
            case "CDLTASUKIGAP" -> 7;
            case "CDLTHRUSTING" -> 11;
            case "CDLTRISTAR" -> 12;
            case "CDLUNIQUE3RIVER" -> 12;
            case "CDLUPSIDEGAP2CROWS" -> 12;
            case "CDLXSIDEGAP3METHODS" -> 2;
            default -> null;
        };
    }
}
