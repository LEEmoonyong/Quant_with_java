package backtest.engine.talib;

/**
 * TA-Lib 캔들 설정 (ta_global.c 의 {@code TA_CandleDefaultSettings}).
 *
 * <p>"몸통이 길다", "꼬리가 아주 짧다" 같은 표현은 절대값이 아니라 <b>직전 N 봉 평균 대비</b>로
 * 정의된다. 이 표가 그 기준이다. TA-Lib 의 {@code TA_SetCandleSettings} 로 바꿀 수 있지만
 * 여기서는 기본값만 지원한다 — 파이썬 쪽에서도 바꾸지 말아야 값이 맞는다.
 */
enum TaCandleSettings {

    /** 직전 10봉 몸통 평균보다 길면 "긴 몸통" */
    BODY_LONG(RangeType.REAL_BODY, 10, 1.0),
    /** 직전 10봉 몸통 평균의 3배보다 길면 "아주 긴 몸통" */
    BODY_VERY_LONG(RangeType.REAL_BODY, 10, 3.0),
    /** 직전 10봉 몸통 평균보다 짧으면 "짧은 몸통" */
    BODY_SHORT(RangeType.REAL_BODY, 10, 1.0),
    /** 직전 10봉 고저폭 평균의 10% 보다 짧으면 "도지 몸통" */
    BODY_DOJI(RangeType.HIGH_LOW, 10, 0.1),
    /** 자기 몸통보다 길면 "긴 꼬리" (평균 기간 0 = 현재 봉 기준) */
    SHADOW_LONG(RangeType.REAL_BODY, 0, 1.0),
    /** 자기 몸통의 2배보다 길면 "아주 긴 꼬리" */
    SHADOW_VERY_LONG(RangeType.REAL_BODY, 0, 2.0),
    /** 직전 10봉 꼬리합 평균의 절반보다 짧으면 "짧은 꼬리" */
    SHADOW_SHORT(RangeType.SHADOWS, 10, 1.0),
    /** 직전 10봉 고저폭 평균의 10% 보다 짧으면 "아주 짧은 꼬리" */
    SHADOW_VERY_SHORT(RangeType.HIGH_LOW, 10, 0.1),
    /** 직전 5봉 고저폭 평균의 20% 이하면 "가깝다" */
    NEAR(RangeType.HIGH_LOW, 5, 0.2),
    /** 직전 5봉 고저폭 평균의 60% 이상이면 "멀다" */
    FAR(RangeType.HIGH_LOW, 5, 0.6),
    /** 직전 5봉 고저폭 평균의 5% 이하면 "같다" */
    EQUAL(RangeType.HIGH_LOW, 5, 0.05);

    enum RangeType { REAL_BODY, HIGH_LOW, SHADOWS }

    final RangeType rangeType;
    final int avgPeriod;
    final double factor;

    TaCandleSettings(RangeType rangeType, int avgPeriod, double factor) {
        this.rangeType = rangeType;
        this.avgPeriod = avgPeriod;
        this.factor = factor;
    }
}
