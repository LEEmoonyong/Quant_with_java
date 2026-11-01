"""
TA-Lib 기대값 생성기 — 자바 구현이 맞는지 판정하는 '정답지'를 만든다.

  pip install TA-Lib
  python tools/talib/gen_input.py
  python tools/talib/gen_expected.py

읽기:
  src/test/resources/talib/input.csv          (수치 함수용 400봉)
  src/test/resources/talib/pattern_input.csv  (캔들패턴용 4000봉)

쓰기:
  src/test/resources/talib/expected_functions.txt
  src/test/resources/talib/expected_patterns.txt

한 줄 형식 (파이프 구분, 출력 1개당 1줄):
  이름 | 입력배열이름,.. | 파라미터값,.. | 출력인덱스 | lookback | 값,..

  - 실수 출력: lookback 구간은 nan
  - 정수 출력: lookback 구간은 0
  - 캔들패턴(expected_patterns.txt): 값 부분이 희소 표기 "인덱스:값,인덱스:값"

자바 쪽 TaLibParityTest 가 이 파일을 읽어 리플렉션으로 backtest.engine.talib.Ta 의
같은 이름 메서드를 호출하고 비교한다. 그래서 **자바 메서드의 인자 순서가 TA-Lib 과
같아야** 테스트가 통과한다 — 순서 일치 자체가 테스트 대상이다.
"""
import csv
import os
import numpy as np
import talib
from talib import abstract

RES = os.path.join(os.path.dirname(__file__), "..", "..",
                   "src", "test", "resources", "talib")

# 기본값 외에 추가로 검증할 파라미터 조합.
# 파라미터 처리(특히 lookback 계산)는 기본값에서만 맞고 다른 값에서 틀리기 쉽다.
ALT_PARAMS = {
    "SMA": [{"timeperiod": 5}, {"timeperiod": 30}],
    "EMA": [{"timeperiod": 5}, {"timeperiod": 33}],
    "WMA": [{"timeperiod": 5}, {"timeperiod": 21}],
    "DEMA": [{"timeperiod": 5}, {"timeperiod": 21}],
    "TEMA": [{"timeperiod": 5}, {"timeperiod": 21}],
    "TRIMA": [{"timeperiod": 5}, {"timeperiod": 20}, {"timeperiod": 21}],
    "KAMA": [{"timeperiod": 5}, {"timeperiod": 21}],
    "T3": [{"timeperiod": 5, "vfactor": 0.7}, {"timeperiod": 9, "vfactor": 0.0}],
    "RSI": [{"timeperiod": 2}, {"timeperiod": 30}],
    "CMO": [{"timeperiod": 5}, {"timeperiod": 21}],
    "WILLR": [{"timeperiod": 5}, {"timeperiod": 30}],
    "ATR": [{"timeperiod": 5}, {"timeperiod": 30}],
    "NATR": [{"timeperiod": 5}],
    "ADX": [{"timeperiod": 5}, {"timeperiod": 30}],
    "ADXR": [{"timeperiod": 5}, {"timeperiod": 30}],
    "DX": [{"timeperiod": 5}],
    "MINUS_DI": [{"timeperiod": 5}],
    "PLUS_DI": [{"timeperiod": 5}],
    "MINUS_DM": [{"timeperiod": 5}],
    "PLUS_DM": [{"timeperiod": 5}],
    "AROON": [{"timeperiod": 5}, {"timeperiod": 25}],
    "AROONOSC": [{"timeperiod": 5}],
    "MFI": [{"timeperiod": 5}, {"timeperiod": 21}],
    "MOM": [{"timeperiod": 1}, {"timeperiod": 20}],
    "ROC": [{"timeperiod": 1}, {"timeperiod": 20}],
    "ROCP": [{"timeperiod": 20}],
    "ROCR": [{"timeperiod": 20}],
    "ROCR100": [{"timeperiod": 20}],
    "TRIX": [{"timeperiod": 5}, {"timeperiod": 18}],
    "PPO": [{"fastperiod": 5, "slowperiod": 13, "matype": 1},
            {"fastperiod": 10, "slowperiod": 30, "matype": 2}],
    "APO": [{"fastperiod": 5, "slowperiod": 13, "matype": 1},
            {"fastperiod": 10, "slowperiod": 30, "matype": 6}],
    "ULTOSC": [{"timeperiod1": 5, "timeperiod2": 10, "timeperiod3": 20}],
    "MIDPOINT": [{"timeperiod": 5}],
    "MIDPRICE": [{"timeperiod": 5}, {"timeperiod": 20}],
    "STDDEV": [{"timeperiod": 5, "nbdev": 1.0}, {"timeperiod": 20, "nbdev": 2.5}],
    "VAR": [{"timeperiod": 5, "nbdev": 1.0}, {"timeperiod": 20, "nbdev": 2.0}],
    "SAR": [{"acceleration": 0.03, "maximum": 0.3}, {"acceleration": 0.01, "maximum": 0.1}],
    "SAREXT": [{"startvalue": 0.0, "offsetonreverse": 0.02,
                "accelerationinitlong": 0.02, "accelerationlong": 0.02, "accelerationmaxlong": 0.2,
                "accelerationinitshort": 0.03, "accelerationshort": 0.03, "accelerationmaxshort": 0.3}],
    "MACD": [{"fastperiod": 5, "slowperiod": 13, "signalperiod": 4}],
    "MACDEXT": [{"fastperiod": 5, "fastmatype": 1, "slowperiod": 13, "slowmatype": 2,
                 "signalperiod": 4, "signalmatype": 6}],
    "MACDFIX": [{"signalperiod": 5}],
    "STOCH": [{"fastk_period": 5, "slowk_period": 3, "slowk_matype": 1,
               "slowd_period": 3, "slowd_matype": 2}],
    "STOCHF": [{"fastk_period": 5, "fastd_period": 4, "fastd_matype": 1}],
    "STOCHRSI": [{"timeperiod": 10, "fastk_period": 5, "fastd_period": 4, "fastd_matype": 1}],
    "BBANDS": [{"timeperiod": 10, "nbdevup": 1.5, "nbdevdn": 2.5, "matype": 1},
               {"timeperiod": 30, "nbdevup": 2.0, "nbdevdn": 2.0, "matype": 6}],
    "ACCBANDS": [{"timeperiod": 10}],
    "MA": [{"timeperiod": 12, "matype": m} for m in range(9)],
    "ADOSC": [{"fastperiod": 2, "slowperiod": 7}],
    "BETA": [{"timeperiod": 10}],
    "CORREL": [{"timeperiod": 10}],
    "LINEARREG": [{"timeperiod": 7}],
    "LINEARREG_ANGLE": [{"timeperiod": 7}],
    "LINEARREG_INTERCEPT": [{"timeperiod": 7}],
    "LINEARREG_SLOPE": [{"timeperiod": 7}],
    "TSF": [{"timeperiod": 7}],
    "SUM": [{"timeperiod": 5}],
    "MAX": [{"timeperiod": 5}],
    "MIN": [{"timeperiod": 5}],
    "MAXINDEX": [{"timeperiod": 5}],
    "MININDEX": [{"timeperiod": 5}],
    "MINMAX": [{"timeperiod": 5}],
    "MINMAXINDEX": [{"timeperiod": 5}],
    "AVGDEV": [{"timeperiod": 5}],
    "IMI": [{"timeperiod": 5}],
    "CCI": [{"timeperiod": 5}, {"timeperiod": 30}],
    "OBV": [],
}

# 침투율(penetration) 인자를 갖는 패턴은 기본값 외에 하나 더 본다.
ALT_PATTERN_PARAMS = {
    "CDLABANDONEDBABY": [{"penetration": 0.5}],
    "CDLDARKCLOUDCOVER": [{"penetration": 0.3}],
    "CDLEVENINGDOJISTAR": [{"penetration": 0.5}],
    "CDLEVENINGSTAR": [{"penetration": 0.5}],
    "CDLMATHOLD": [{"penetration": 0.3}],
    "CDLMORNINGDOJISTAR": [{"penetration": 0.5}],
    "CDLMORNINGSTAR": [{"penetration": 0.5}],
}


def load(path):
    with open(path, newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    return {
        "open": np.array([float(r["open"]) for r in rows]),
        "high": np.array([float(r["high"]) for r in rows]),
        "low": np.array([float(r["low"]) for r in rows]),
        "close": np.array([float(r["close"]) for r in rows]),
        "volume": np.array([float(r["volume"]) for r in rows]),
    }


def input_arrays(name, data):
    """TA-Lib 이 선언한 입력 이름 순서대로 배열을 고른다."""
    info = abstract.Function(name).info
    names = []
    for key, val in info["input_names"].items():
        if isinstance(val, list):
            names.extend(val)
        elif key == "price":
            names.append(val)
        else:
            names.append(val)
    # real / real0 / real1 은 어느 시리즈를 넣을지 여기서 정한다.
    mapping = {"real": "close", "real0": "close", "real1": "high",
               "periods": "close"}
    arrays, labels = [], []
    for n in names:
        src = mapping.get(n, n)
        arrays.append(data[src])
        labels.append(n)
    return arrays, labels


def fmt_real(v):
    if v is None or (isinstance(v, float) and np.isnan(v)):
        return "nan"
    return "%.12g" % float(v)


def emit(name, data, params, sparse):
    fn = abstract.Function(name)
    arrays, labels = input_arrays(name, data)
    declared = list(fn.info["parameters"].items())
    values = [params.get(k, d) for k, d in declared]

    raw = getattr(talib, name)(*arrays, *values)
    outs = list(raw) if isinstance(raw, tuple) else [raw]

    # lookback: 첫 유효값 인덱스와 같다. 정수 출력은 0으로 채워지므로
    # abstract API 의 lookback 을 쓴다.
    fn.parameters = {k: v for (k, _), v in zip(declared, values)}
    lookback = fn.lookback

    lines = []
    pstr = ",".join(repr(float(v)) if isinstance(v, float) else str(v) for v in values)
    for oi, arr in enumerate(outs):
        is_int = arr.dtype.kind in "iu"
        if sparse:
            body = ",".join(f"{i}:{int(arr[i])}" for i in np.nonzero(arr)[0])
        elif is_int:
            body = ",".join(str(int(x)) for x in arr)
        else:
            body = ",".join(fmt_real(x) for x in arr)
        lines.append(f"{name}|{','.join(labels)}|{pstr}|{oi}|{lookback}|{body}")
    return lines


def main():
    data = load(os.path.join(RES, "input.csv"))
    pdata = load(os.path.join(RES, "pattern_input.csv"))
    patterns = set(talib.get_function_groups()["Pattern Recognition"])
    nonpattern = sorted(set(talib.get_functions()) - patterns - {"MAVP"})

    flines, plines = [], []
    for name in nonpattern:
        cases = [{}] + ALT_PARAMS.get(name, [])
        for c in cases:
            flines.extend(emit(name, data, c, sparse=False))
    for name in sorted(patterns):
        cases = [{}] + ALT_PATTERN_PARAMS.get(name, [])
        for c in cases:
            plines.extend(emit(name, pdata, c, sparse=True))

    with open(os.path.join(RES, "expected_functions.txt"), "w",
              newline="\n", encoding="utf-8") as f:
        f.write("\n".join(flines) + "\n")
    with open(os.path.join(RES, "expected_patterns.txt"), "w",
              newline="\n", encoding="utf-8") as f:
        f.write("\n".join(plines) + "\n")

    print(f"functions: {len(nonpattern)} funcs -> {len(flines)} series")
    print(f"patterns : {len(patterns)} funcs -> {len(plines)} series")


if __name__ == "__main__":
    main()
