"""
TA-Lib 함수 목록(이름·인자·출력)을 코드로 뽑아낸다.

손으로 적으면 인자 이름이나 기본값이 파이썬과 어긋나고, 그러면 사람이 전략을 옮겨
적을 때 조용히 틀린다. 그래서 TA-Lib 자체를 원본으로 삼아 생성한다.

  python tools/talib/gen_registry.py

출력:
  src/main/resources/talib/functions.json   (백엔드 레지스트리 + 프론트 위저드가 함께 씀)
"""
import json
import os

import talib
from talib import abstract

OUT = os.path.join(os.path.dirname(__file__), "..", "..",
                   "src", "main", "resources", "talib", "functions.json")

# 한국어 설명 — 전략 빌더에서 사람이 고를 때 보이는 이름.
KO = {
    "WILLR": "윌리엄스 %R", "MFI": "자금흐름지수", "SAR": "파라볼릭 SAR",
    "SAREXT": "파라볼릭 SAR (확장)", "ADXR": "ADX 평활", "AROON": "아룬",
    "AROONOSC": "아룬 오실레이터", "CMO": "챈드 모멘텀 오실레이터", "MOM": "모멘텀",
    "PPO": "가격 오실레이터 (%)", "APO": "가격 오실레이터 (절대)", "TRIX": "TRIX",
    "ULTOSC": "얼티밋 오실레이터", "NATR": "정규화 ATR", "STOCHRSI": "스토캐스틱 RSI",
    "DEMA": "이중지수이동평균", "TEMA": "삼중지수이동평균", "WMA": "가중이동평균",
    "TRIMA": "삼각이동평균", "KAMA": "적응형이동평균", "T3": "T3 이동평균",
    "STDDEV": "표준편차", "MIDPRICE": "중간가격", "MIDPOINT": "중간값",
    "SMA": "단순이동평균", "EMA": "지수이동평균", "RSI": "상대강도지수",
    "ATR": "ATR", "MACD": "MACD", "MACDEXT": "MACD (MA 지정)", "MACDFIX": "MACD (12/26 고정)",
    "BBANDS": "볼린저 밴드", "ACCBANDS": "가속 밴드", "STOCH": "스토캐스틱 (느림)",
    "STOCHF": "스토캐스틱 (빠름)", "ROC": "변화율", "ROCP": "변화율 (비율)",
    "ROCR": "변화율 (배수)", "ROCR100": "변화율 (배수x100)", "CCI": "CCI",
    "OBV": "OBV", "ADX": "ADX", "DX": "DX", "PLUS_DI": "+DI", "MINUS_DI": "-DI",
    "PLUS_DM": "+DM", "MINUS_DM": "-DM", "AD": "누적분포", "ADOSC": "차이킨 오실레이터",
    "TRANGE": "트루레인지", "BOP": "세력균형", "IMI": "장중모멘텀지수",
    "MA": "이동평균 (종류 지정)", "MAMA": "MESA 적응형이동평균",
    "LINEARREG": "선형회귀", "LINEARREG_ANGLE": "선형회귀 각도",
    "LINEARREG_INTERCEPT": "선형회귀 절편", "LINEARREG_SLOPE": "선형회귀 기울기",
    "TSF": "시계열예측", "VAR": "분산", "CORREL": "상관계수", "BETA": "베타",
    "AVGDEV": "평균편차", "SUM": "합", "MAX": "최대", "MIN": "최소",
    "MAXINDEX": "최대 위치", "MININDEX": "최소 위치", "MINMAX": "최소/최대",
    "MINMAXINDEX": "최소/최대 위치", "AVGPRICE": "평균가", "MEDPRICE": "중간가",
    "TYPPRICE": "대표가", "WCLPRICE": "가중종가",
    "HT_DCPERIOD": "힐베르트 지배주기", "HT_DCPHASE": "힐베르트 지배위상",
    "HT_PHASOR": "힐베르트 페이저", "HT_SINE": "힐베르트 사인",
    "HT_TRENDLINE": "힐베르트 추세선", "HT_TRENDMODE": "힐베르트 추세/사이클 판정",
}

GROUP_KO = {
    "Overlap Studies": "이동평균·밴드",
    "Momentum Indicators": "모멘텀",
    "Volume Indicators": "거래량",
    "Volatility Indicators": "변동성",
    "Price Transform": "가격변환",
    "Cycle Indicators": "사이클",
    "Statistic Functions": "통계",
    "Math Transform": "수학 함수",
    "Math Operators": "수학 연산",
    "Pattern Recognition": "캔들패턴",
}

# 단일 시리즈 입력에 어떤 가격을 넣을지. gen_expected.py 및 자바 TaSeries 와 같아야 한다.
REAL_SOURCE = {"real": "close", "real0": "close", "real1": "high"}


TS_OUT = os.path.join(os.path.dirname(__file__), "..", "..",
                      "frontend", "src", "config", "talibIndicators.ts")

# 전략 빌더 카테고리 id. ruleCategorySchema.ts 의 RULE_CATEGORIES 와 짝을 맞춘다.
GROUP_CATEGORY = {
    "Overlap Studies": "TALIB_OVERLAP",
    "Momentum Indicators": "TALIB_MOMENTUM",
    "Volume Indicators": "TALIB_VOLUME",
    "Volatility Indicators": "TALIB_VOLATILITY",
    "Price Transform": "TALIB_PRICE",
    "Cycle Indicators": "TALIB_CYCLE",
    "Statistic Functions": "TALIB_STAT",
    "Math Transform": "TALIB_MATH",
    "Math Operators": "TALIB_MATH",
    "Pattern Recognition": "TALIB_PATTERN",
}

VALUE_CONDITIONS = [
    ("'>'", "초과"),
    ("'<'", "미만"),
    ("'>='", "이상"),
    ("'<='", "이하"),
    ("'crossesAbove'", "상향 돌파"),
    ("'crossesBelow'", "하향 돌파"),
]

# 캔들패턴 값은 0 / +100 / -100 뿐이라 임계값 0 과의 비교로 방향을 고른다.
PATTERN_CONDITIONS = [
    ("'>'", "강세 신호 (+100)"),
    ("'<'", "약세 신호 (-100)"),
]


def js(s):
    return "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'"


def write_frontend(specs):
    lines = [
        "/*",
        " * 이 파일은 생성물이다. 직접 고치지 말고 아래를 다시 실행할 것.",
        " *   python tools/talib/gen_registry.py",
        " *",
        " * 여기서 고를 수 있는 지표는 파이썬 TA-Lib 이 전부 표현할 수 있어야 한다.",
        " * 그래서 목록을 손으로 적지 않고 TA-Lib 자체에서 뽑는다.",
        " *",
        " * id 형식: 'TALIB:<함수>' 또는 출력이 여러 개면 'TALIB:<함수>.<출력>'",
        " * params 의 key 는 TA-Lib 인자 이름 그대로라, 그대로 파이썬 호출로 옮겨 적을 수 있다.",
        " */",
        "import type { IndicatorOption } from './indicatorSchema';",
        "",
        "export const TALIB_INDICATORS: IndicatorOption[] = [",
    ]
    count = 0
    for s in specs:
        cat = GROUP_CATEGORY.get(s["group"], "TALIB_MATH")
        is_pattern = s["name"].startswith("CDL")
        conds = PATTERN_CONDITIONS if is_pattern else VALUE_CONDITIONS
        cond_ts = ", ".join(
            "{ value: %s, label: %s }" % (v, js(l)) for v, l in conds)
        params_ts = ", ".join(
            "{ key: %s, label: %s, default: %s%s }"
            % (js(p["name"]), js(p["name"]),
               repr(p["default"]) if p["type"] == "int" else repr(float(p["default"])),
               "" if p["type"] == "int" else ", step: 0.01")
            for p in s["params"])

        outputs = s["outputs"]
        multi = len(outputs) > 1
        for out_name in outputs:
            rid = "TALIB:%s%s" % (s["name"], ("." + out_name) if multi else "")
            label = s["name"] if s["labelKo"] == s["name"] else "%s — %s" % (s["name"], s["labelKo"])
            if multi:
                label += " [%s]" % out_name
            lines.append(
                "  { id: %s, label: %s, category: %s, params: [%s], "
                "conditions: [%s], needsValue: true, defaultValue: 0 },"
                % (js(rid), js(label), js(cat), params_ts, cond_ts))
            count += 1
    lines.append("];")
    lines.append("")

    os.makedirs(os.path.dirname(TS_OUT), exist_ok=True)
    with open(TS_OUT, "w", newline="\n", encoding="utf-8") as fp:
        fp.write("\n".join(lines))
    print(f"{TS_OUT}: {count} options")


def main():
    groups = talib.get_function_groups()
    of_group = {}
    for g, names in groups.items():
        for n in names:
            of_group[n] = g

    out = []
    for name in sorted(talib.get_functions()):
        if name == "MAVP":
            # 파이썬 쪽에서 노출하지 않는 함수. 여기서 고를 수 있으면 옮겨 적을 수 없다.
            continue
        f = abstract.Function(name)
        info = f.info

        inputs = []
        for key, val in info["input_names"].items():
            if isinstance(val, list):
                inputs.extend(val)
            else:
                inputs.append(val)
        inputs = [REAL_SOURCE.get(i, i) if i in REAL_SOURCE else i for i in inputs]

        params = []
        for pname, pdef in info["parameters"].items():
            params.append({
                "name": pname,
                "default": pdef,
                "type": "float" if isinstance(pdef, float) else "int",
            })

        integer_output = "integer" in info["output_flags"] or name.startswith("CDL")
        out.append({
            "name": name,
            "group": of_group[name],
            "groupKo": GROUP_KO.get(of_group[name], of_group[name]),
            "labelKo": KO.get(name, name),
            "inputs": inputs,
            "params": params,
            "outputs": f.output_names,
            "integerOutput": bool(integer_output),
            "lookback": f.lookback,
        })

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", newline="\n", encoding="utf-8") as fp:
        json.dump(out, fp, ensure_ascii=False, indent=1)
        fp.write("\n")
    print(f"{OUT}: {len(out)} functions")

    write_frontend(out)


if __name__ == "__main__":
    main()
