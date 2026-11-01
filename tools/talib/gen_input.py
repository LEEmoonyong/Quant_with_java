"""
TA-Lib 대조 테스트용 고정 입력 데이터 생성기.

결정론적 LCG로 OHLCV를 만든다. 파이썬/자바 양쪽이 같은 숫자를 봐야 하므로
난수를 코드로 재현하지 않고 **CSV 파일 하나를 진실의 원본**으로 삼는다.
자바 테스트는 이 CSV를 읽고, 파이썬 생성기도 이 CSV를 읽어 기대값을 만든다.

  python tools/talib/gen_input.py

출력:
  src/test/resources/talib/input.csv          400봉  — 수치 함수 대조용
  src/test/resources/talib/pattern_input.csv  4000봉 — 캔들패턴 대조용
                                              (희귀 패턴이 나오도록 변동성/갭을 키움)
"""
import os

OUT_DIR = os.path.join(os.path.dirname(__file__), "..", "..",
                       "src", "test", "resources", "talib")


class Lcg:
    """glibc 계열 LCG. 자바에서 재현할 필요는 없지만 생성이 재현 가능해야 한다."""

    def __init__(self, seed):
        self.s = seed & 0x7FFFFFFF

    def next_int(self):
        self.s = (1103515245 * self.s + 12345) & 0x7FFFFFFF
        return self.s

    def unit(self):
        """[0,1)"""
        return self.next_int() / 2147483648.0

    def sym(self):
        """[-1,1)"""
        return self.unit() * 2.0 - 1.0


def round6(x):
    return round(x, 6)


def gen_normal(n, seed):
    """
    수치 함수용. 추세/횡보/되돌림이 섞이도록 사인 드리프트를 얹은 랜덤워크.
    ADX·AROON·SAR 같은 추세 지표가 의미 있는 값을 갖게 하려면 추세 구간이 필요하다.
    """
    import math
    rng = Lcg(seed)
    bars = []
    price = 100.0
    for i in range(n):
        drift = 0.35 * math.sin(i / 37.0) + 0.18 * math.sin(i / 11.0)
        price = max(5.0, price + drift + 0.9 * rng.sym())
        rng_span = 0.4 + 1.6 * rng.unit()
        o = price + 0.5 * rng.sym() * rng_span
        c = price + 0.5 * rng.sym() * rng_span
        h = max(o, c) + rng.unit() * rng_span
        l = min(o, c) - rng.unit() * rng_span
        l = max(l, 0.01)
        v = 100000 + int(rng.unit() * 900000)
        bars.append((round6(o), round6(h), round6(l), round6(c), v))
    return bars


def gen_patterns(n, seed):
    """
    캔들패턴용. 도지·마루보즈·갭·긴꼬리가 자주 나오도록 봉 유형을 섞는다.
    CDLABANDONEDBABY 처럼 갭이 필수인 패턴은 평범한 랜덤워크에서 절대 안 나온다.
    """
    import math
    rng = Lcg(seed)
    bars = []
    price = 100.0
    for i in range(n):
        drift = 1.1 * math.sin(i / 23.0) + 0.5 * math.sin(i / 7.0)
        gap = 0.0
        kind = rng.next_int() % 10
        if kind == 0:                      # 갭 상승/하락
            gap = (1.2 + 2.5 * rng.unit()) * (1 if rng.unit() > 0.5 else -1)
        price = max(5.0, price + drift + 1.4 * rng.sym() + gap)

        span = 0.3 + 3.2 * rng.unit()
        if kind == 1:                      # 도지 (시가=종가)
            o = c = price
        elif kind == 2:                    # 마루보즈 (꼬리 없음)
            o = price - 0.5 * span
            c = price + 0.5 * span
            if rng.unit() > 0.5:
                o, c = c, o
        elif kind == 3:                    # 몸통 아주 짧음
            o = price
            c = price + 0.04 * span * (1 if rng.unit() > 0.5 else -1)
        else:
            o = price + 0.5 * rng.sym() * span
            c = price + 0.5 * rng.sym() * span

        if kind == 2:
            h, l = max(o, c), min(o, c)
        elif kind == 4:                    # 긴 아래꼬리 (해머/타쿠리)
            h = max(o, c) + 0.05 * span
            l = min(o, c) - (1.5 + 2.0 * rng.unit()) * span
        elif kind == 5:                    # 긴 위꼬리 (슈팅스타)
            h = max(o, c) + (1.5 + 2.0 * rng.unit()) * span
            l = min(o, c) - 0.05 * span
        else:
            h = max(o, c) + rng.unit() * span
            l = min(o, c) - rng.unit() * span
        l = max(l, 0.01)
        h = max(h, l + 0.001)
        v = 100000 + int(rng.unit() * 900000)
        bars.append((round6(o), round6(h), round6(l), round6(c), v))
    return bars


def _c(o, h, l, c):
    return (o, h, l, c)


def _filler(base, n=16, body=1.0):
    """
    주입 블록 앞뒤에 두는 평범한 봉. TA-Lib 패턴은 '직전 10봉 평균 몸통' 같은
    기준을 쓰기 때문에, 기준선을 예측 가능하게 만들어 두어야 패턴이 성립한다.
    """
    out = []
    p = base
    for i in range(n):
        o = p
        c = p + (body if i % 2 == 0 else -body)
        out.append(_c(o, max(o, c) + 0.25, min(o, c) - 0.25, c))
        p = c
    return out


# 랜덤워크에서는 절대 나오지 않는 희귀 패턴 14종을 손으로 만든 봉 배열.
# 이게 없으면 해당 패턴의 기대값이 전부 0이라 테스트가 아무것도 검증하지 못한다.
INJECTED = {
    'CDL2CROWS': lambda b: [
        _c(b, b + 6.2, b - 0.2, b + 6.0),
        _c(b + 8.0, b + 8.4, b + 6.8, b + 7.0),
        _c(b + 7.4, b + 7.6, b + 3.0, b + 3.2),
    ],
    'CDL3BLACKCROWS': lambda b: [
        _c(b, b + 6.2, b - 0.2, b + 6.0),
        _c(b + 5.0, b + 5.1, b - 0.1, b + 0.0),
        _c(b + 3.0, b + 3.1, b - 3.1, b - 3.0),
        _c(b + 0.0, b + 0.1, b - 6.1, b - 6.0),
    ],
    'CDL3STARSINSOUTH': lambda b: [
        _c(b + 3.0, b + 3.1, b - 6.0, b + 0.0),
        _c(b + 1.5, b + 1.6, b - 2.0, b - 1.0),
        _c(b + 0.2, b + 0.24, b - 0.14, b - 0.1),
    ],
    'CDL3WHITESOLDIERS': lambda b: [
        _c(b, b + 0.1, b - 4.0, b - 3.9),
        _c(b - 3.0, b + 2.1, b - 3.1, b + 2.0),
        _c(b + 0.5, b + 5.1, b + 0.4, b + 5.0),
        _c(b + 3.5, b + 8.1, b + 3.4, b + 8.0),
    ],
    'CDLABANDONEDBABY': lambda b: [
        _c(b, b + 6.2, b - 0.2, b + 6.0),
        _c(b + 9.0, b + 9.3, b + 8.7, b + 9.0),
        _c(b + 5.0, b + 5.2, b + 1.4, b + 1.5),
    ],
    'CDLBREAKAWAY': lambda b: [
        _c(b, b + 0.2, b - 6.2, b - 6.0),
        _c(b - 8.0, b - 7.8, b - 9.2, b - 9.0),
        _c(b - 9.2, b - 9.0, b - 11.2, b - 11.0),
        _c(b - 11.0, b - 10.8, b - 13.2, b - 13.0),
        _c(b - 12.8, b - 7.0, b - 12.9, b - 7.1),
    ],
    'CDLCONCEALBABYSWALL': lambda b: [
        _c(b, b, b - 5.0, b - 5.0),
        _c(b - 5.0, b - 5.0, b - 10.0, b - 10.0),
        _c(b - 10.5, b - 6.0, b - 11.2, b - 11.0),
        _c(b - 5.0, b - 4.9, b - 12.5, b - 12.0),
    ],
    'CDLIDENTICAL3CROWS': lambda b: [
        _c(b, b + 0.1, b - 6.1, b - 6.0),
        _c(b - 6.0, b - 5.9, b - 12.1, b - 12.0),
        _c(b - 12.0, b - 11.9, b - 18.1, b - 18.0),
    ],
    'CDLKICKING': lambda b: [
        _c(b, b, b - 5.0, b - 5.0),
        _c(b + 2.0, b + 9.0, b + 2.0, b + 9.0),
    ],
    'CDLLADDERBOTTOM': lambda b: [
        _c(b, b + 0.1, b - 5.1, b - 5.0),
        _c(b - 2.0, b - 1.9, b - 8.1, b - 8.0),
        _c(b - 5.0, b - 4.9, b - 11.1, b - 11.0),
        _c(b - 9.0, b - 6.0, b - 12.1, b - 12.0),
        _c(b - 7.0, b - 2.0, b - 7.1, b - 2.5),
    ],
    'CDLMATHOLD': lambda b: [
        _c(b, b + 8.1, b - 0.1, b + 8.0),
        _c(b + 9.5, b + 9.6, b + 8.9, b + 9.0),
        _c(b + 7.5, b + 7.6, b + 6.9, b + 7.0),
        _c(b + 7.0, b + 7.1, b + 6.4, b + 6.5),
        _c(b + 7.0, b + 12.1, b + 6.9, b + 12.0),
    ],
    'CDLRISEFALL3METHODS': lambda b: [
        _c(b, b + 8.2, b - 0.2, b + 8.0),
        _c(b + 7.0, b + 7.2, b + 5.8, b + 6.0),
        _c(b + 6.0, b + 6.2, b + 4.8, b + 5.0),
        _c(b + 5.0, b + 5.2, b + 3.8, b + 4.0),
        _c(b + 4.5, b + 10.2, b + 4.4, b + 10.0),
    ],
    'CDLUPSIDEGAP2CROWS': lambda b: [
        _c(b, b + 6.2, b - 0.2, b + 6.0),
        _c(b + 9.0, b + 9.2, b + 7.8, b + 8.0),
        _c(b + 10.0, b + 10.2, b + 6.5, b + 6.8),
    ],
}


def gen_injected(start_price, rng_seed=7):
    rng = Lcg(rng_seed)
    bars = []
    base = start_price
    for name in sorted(INJECTED):
        bars.extend(_filler(base, 16))
        b = bars[-1][3]
        bars.extend(INJECTED[name](b))
        bars.extend(_filler(bars[-1][3], 6))
        base = bars[-1][3]
    out = []
    for o, h, l, c in bars:
        v = 100000 + int(rng.unit() * 900000)
        out.append((round6(o), round6(h), round6(l), round6(c), v))
    return out


def write_csv(path, bars):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", newline="\n", encoding="utf-8") as f:
        f.write("open,high,low,close,volume\n")
        for o, h, l, c, v in bars:
            f.write(f"{o!r},{h!r},{l!r},{c!r},{v}\n")
    print(f"{path}: {len(bars)} bars")


if __name__ == "__main__":
    write_csv(os.path.join(OUT_DIR, "input.csv"), gen_normal(400, 20240501))
    pat = gen_patterns(4000, 20240502)
    pat += gen_injected(pat[-1][3])
    write_csv(os.path.join(OUT_DIR, "pattern_input.csv"), pat)
