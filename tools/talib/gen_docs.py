"""
docs/TALIB_FUNCTIONS.md (함수 목록 + lookback 표) 생성기.

  python tools/talib/gen_docs.py

lookback 공식은 자바 TaLookback.of() 와 같은 내용이다. 숫자는 TA-Lib 이 알려준
기본값 기준 lookback 이라 손으로 적은 공식과 어긋나면 여기서 바로 드러난다.
"""
import json
import os

RES = os.path.join(os.path.dirname(__file__), "..", "..",
                   "src", "main", "resources", "talib", "functions.json")
OUT = os.path.join(os.path.dirname(__file__), "..", "..", "docs", "TALIB_FUNCTIONS.md")

# 파라미터에 따라 달라지는 lookback 공식 (TaLookback.java 와 동일)
FORMULA = {
    "SMA": "timeperiod-1", "EMA": "timeperiod-1", "WMA": "timeperiod-1",
    "TRIMA": "timeperiod-1", "MIDPOINT": "timeperiod-1", "MIDPRICE": "timeperiod-1",
    "DEMA": "(timeperiod-1)*2", "TEMA": "(timeperiod-1)*3",
    "KAMA": "timeperiod", "T3": "6*(timeperiod-1)",
    "MA": "MA 종류별 lookback", "BBANDS": "MA(timeperiod, matype) 의 lookback",
    "ACCBANDS": "timeperiod-1", "SAR": "1", "SAREXT": "1", "TRANGE": "1",
    "MAMA": "32", "HT_TRENDLINE": "63", "HT_DCPHASE": "63", "HT_SINE": "63",
    "HT_TRENDMODE": "63", "HT_DCPERIOD": "32", "HT_PHASOR": "32",
    "ADX": "2*timeperiod-1", "ADXR": "3*timeperiod-2",
    "DX": "timeperiod", "MINUS_DI": "timeperiod", "PLUS_DI": "timeperiod",
    "MFI": "timeperiod", "RSI": "timeperiod", "CMO": "timeperiod", "MOM": "timeperiod",
    "ROC": "timeperiod", "ROCP": "timeperiod", "ROCR": "timeperiod", "ROCR100": "timeperiod",
    "AROON": "timeperiod", "AROONOSC": "timeperiod",
    "MINUS_DM": "timeperiod-1", "PLUS_DM": "timeperiod-1", "CCI": "timeperiod-1",
    "WILLR": "timeperiod-1", "IMI": "timeperiod-1", "BOP": "0",
    "APO": "MA(max(fast,slow), matype) 의 lookback",
    "PPO": "MA(max(fast,slow), matype) 의 lookback",
    "MACD": "(slowperiod-1)+(signalperiod-1)",
    "MACDEXT": "max(MA(fast),MA(slow)) + MA(signal)",
    "MACDFIX": "25+(signalperiod-1)",
    "STOCH": "(fastk_period-1)+MA(slowk)+MA(slowd)",
    "STOCHF": "(fastk_period-1)+MA(fastd)",
    "STOCHRSI": "timeperiod+(fastk_period-1)+MA(fastd)",
    "TRIX": "3*(timeperiod-1)+1",
    "ULTOSC": "max(timeperiod1, timeperiod2, timeperiod3)",
    "ATR": "timeperiod", "NATR": "timeperiod",
    "AD": "0", "OBV": "0", "ADOSC": "max(fastperiod,slowperiod)-1",
    "AVGPRICE": "0", "MEDPRICE": "0", "TYPPRICE": "0", "WCLPRICE": "0",
    "BETA": "timeperiod", "CORREL": "timeperiod-1",
    "LINEARREG": "timeperiod-1", "LINEARREG_ANGLE": "timeperiod-1",
    "LINEARREG_INTERCEPT": "timeperiod-1", "LINEARREG_SLOPE": "timeperiod-1",
    "TSF": "timeperiod-1", "STDDEV": "timeperiod-1", "VAR": "timeperiod-1",
    "AVGDEV": "timeperiod-1",
    "SUM": "timeperiod-1", "MAX": "timeperiod-1", "MIN": "timeperiod-1",
    "MAXINDEX": "timeperiod-1", "MININDEX": "timeperiod-1",
    "MINMAX": "timeperiod-1", "MINMAXINDEX": "timeperiod-1",
    "ADD": "0", "SUB": "0", "MULT": "0", "DIV": "0",
}
for m in ["ACOS", "ASIN", "ATAN", "CEIL", "COS", "COSH", "EXP", "FLOOR",
          "LN", "LOG10", "SIN", "SINH", "SQRT", "TAN", "TANH"]:
    FORMULA[m] = "0"

GROUP_ORDER = [
    "Overlap Studies", "Momentum Indicators", "Volatility Indicators",
    "Volume Indicators", "Price Transform", "Statistic Functions",
    "Cycle Indicators", "Math Transform", "Math Operators", "Pattern Recognition",
]


def fmt_default(p):
    return ("%g" % p["default"]) if p["type"] == "float" else str(int(p["default"]))


def main():
    specs = json.load(open(RES, encoding="utf-8"))
    by_group = {}
    for s in specs:
        by_group.setdefault(s["group"], []).append(s)

    out = [
        "# TA-Lib 함수 목록과 lookback",
        "",
        "이 파일은 생성물이다. 고치려면 `python tools/talib/gen_docs.py` 를 다시 실행할 것.",
        "",
        "- **lookback** 은 워밍업 길이다. `out[lookback]` 이 첫 유효값이고 그 앞은 NaN",
        "  (정수 출력 함수는 0). 파이썬 `Function(name).lookback` 과 같은 값이다.",
        "- **기본 lookback** 은 아래 기본 파라미터를 그대로 썼을 때의 값이다.",
        "- 자바에서는 `Ta.lookback(\"WILLR\", 14)` 로 조회한다.",
        "",
        "총 %d개 (파이썬 TA-Lib 이 노출하는 전체 목록에서 MAVP 만 제외)." % len(specs),
        "",
    ]

    for g in GROUP_ORDER:
        items = sorted(by_group.get(g, []), key=lambda x: x["name"])
        if not items:
            continue
        out.append("## %s (%s) — %d개" % (items[0]["groupKo"], g, len(items)))
        out.append("")
        out.append("| 함수 | 입력 | 파라미터(기본값) | 출력 | lookback | 기본 lookback |")
        out.append("|---|---|---|---|---|---|")
        for s in items:
            params = ", ".join("%s=%s" % (p["name"], fmt_default(p)) for p in s["params"]) or "-"
            outputs = ", ".join(s["outputs"])
            formula = FORMULA.get(s["name"], "-")
            out.append("| `%s` | %s | %s | %s | %s | %d |"
                       % (s["name"], ", ".join(s["inputs"]), params, outputs, formula, s["lookback"]))
        out.append("")

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", newline="\n", encoding="utf-8") as f:
        f.write("\n".join(out))
    print(f"{OUT}: {len(specs)} functions")


if __name__ == "__main__":
    main()
