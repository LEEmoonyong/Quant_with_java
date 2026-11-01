# TA-Lib 호환 지표

## 왜 만들었나

이 백테스터는 **전략을 고르는** 쪽이고, 실제 주문은 별도의 파이썬 프로그램이 낸다.
사람이 여기서 백테스트로 전략을 정한 뒤 같은 전략을 파이썬에 다시 만든다.
그래서 **여기서 고를 수 있는 지표는 파이썬(TA-Lib)이 전부 표현할 수 있어야** 한다.

- 함수 이름·인자 순서·출력 이름을 TA-Lib 과 같게 맞췄다. 옮겨 적을 때 헷갈릴 여지를 없애려는 것이다.
- 파이썬 TA-Lib 이 노출하는 161개 중 **160개**를 구현했다. 목록은 [TALIB_FUNCTIONS.md](TALIB_FUNCTIONS.md).
- 빠진 하나는 `MAVP` 다. 파이썬 쪽에서 노출하지 않으므로 **일부러 넣지 않았다** —
  여기서 고를 수 있는데 저쪽에서 못 쓰면 애초에 옮겨 적을 수가 없다.

## 값이 TA-Lib 과 같다는 근거

`TaLibParityTest` 가 실제 TA-Lib(파이썬 바인딩 0.7.1)이 만든 기대값과 전수 대조한다.

| 대상 | 개수 |
|---|---|
| 비패턴 함수 | 99개 / 238개 시리즈 (기본값 + 다른 파라미터 조합) |
| 캔들패턴 | 61개 / 68개 시리즈 (침투율 인자 변형 포함) |
| lookback | 전 함수·전 조합 |

허용 오차는 상대 1e-9 이다. 부동소수점 누산 순서 차이만 흡수할 정도로 좁게 잡았고,
계산식이 다르면 반드시 걸린다.

기대값 생성 방법은 아래 [기대값 다시 만들기](#기대값-다시-만들기) 참고.

### 특히 갈리기 쉬운 지점 (전부 TA-Lib 쪽에 맞췄다)

- **EMA 첫 값** — 앞 `timeperiod` 개의 SMA 로 시드한다. 첫 값을 그대로 쓰지 않는다.
- **RSI/CMO 평활** — Wilder 방식. 롤링 윈도우 평균이 아니다.
- **ATR/ADX 평활** — Wilder. ADX 는 DX 를 한 번 더 평활하는 이중 평활이다.
- **워밍업 구간** — TA-Lib 은 비운다. 여기서는 실수 출력이면 `NaN`, 정수 출력이면 `0` 이다
  (파이썬 래퍼와 같은 규약).
- **MACD 내부 EMA** — TA-Lib 은 MACD 안에서 쓰는 fast EMA 를 `EMA(12)` 시리즈와 다른 위치에서
  시드한다. 이상해 보이지만 TA-Lib 의 동작이라 그대로 따랐다. 양쪽이 같은 값을 본다.
- **ULTOSC 기간 순서** — 인자로 준 순서를 무시하고 정렬해서 쓴다. 가중치 4 가 붙는 쪽이 가장 짧은 기간이다.
- **캔들패턴 기준선** — "몸통이 길다", "꼬리가 아주 짧다" 는 전부 *직전 N 봉 평균 대비*다.
  기준값을 누산합으로 굴리는 것까지 TA-Lib 과 똑같이 했다. 매번 다시 더하면 부동소수점 끝자리가
  갈리고, 그게 임계값 비교를 뒤집을 수 있다.

### 지원하지 않는 TA-Lib 설정

아래는 **기본값 기준으로만** 맞춰져 있다. 파이썬 쪽에서도 건드리면 안 된다.

- `talib.set_unstable_period(...)` — 전부 0 기준
- `talib.set_compatibility(...)` — DEFAULT 기준 (METASTOCK 모드 아님)
- `TA_SetCandleSettings(...)` — 캔들패턴 기준값은 TA-Lib 기본 설정 그대로

---

## 기존 `Indicators.java` 와의 차이

**기존 13계열의 값은 하나도 바꾸지 않았다.** 이미 그 값으로 돌린 백테스트가 있기 때문이다.
TA-Lib 값이 필요하면 `Ta` / `TALIB:` 쪽을 쓴다. 둘은 별개이고 섞어 쓰면 안 된다.

400봉 표본으로 실측한 차이는 다음과 같다.

### 값이 같은 것 — 그대로 써도 된다

| 기존 | TA-Lib | 비고 |
|---|---|---|
| `Indicators.emaSeries(bars, p)` | `Ta.EMA(close, p)` | 완전 일치 |
| `Indicators.rocSeries(bars, p)` | `Ta.ROC(close, p)` | 완전 일치 |
| `Indicators.obvSeries(bars)` | `Ta.OBV(close, volume)` | 완전 일치 |
| `Indicators.stochSeries(...).k()` | `Ta.STOCHF(...).fastk()` | 완전 일치 (%K 한정) |
| `Indicators.highest(bars, ...)` | `Ta.MAX(high, p)` | 완전 일치 |
| `Indicators.lowest(bars, ...)` | `Ta.MIN(low, p)` | 완전 일치 |

### 값이 다른 것

| 기존 | 차이의 이유 | 실측 최대차 |
|---|---|---|
| `smaSeries` | **1봉 밀려 있다.** `out[i]` 가 `i-period..i-1` 평균이라 현재 봉을 뺀다. TA-Lib 은 현재 봉을 포함한다. | 0.77 (0.62%) |
| `rsiSeries` | Wilder 평활이 아니라 **최근 period 개 변화량의 단순 평균**이다. | 29.7 (73%) |
| `atrSeries` | Wilder 평활이 아니라 **TR 의 단순 평균**이다. | 0.27 (16.6%) |
| `adxSeries` | 평활 계수가 Wilder(`1/period`)가 아니라 EMA(`2/(period+1)`)다. 시드도 다르다. | 30.1 (113%) |
| `bollingerSeries` | 중심선이 위의 `smaSeries` 라 1봉 밀려 있다. | 0.68 (0.49%) |
| `macdSeries` | fast/slow EMA 시드 위치가 다르다. signal 은 앞쪽 0 값이 섞인 배열을 EMA 해서 더 크게 벌어진다. | line 0.014 / signal 2.67 |
| `stochSeries().d()` | %D 를 **EMA** 로 구한다. TA-Lib 기본은 SMA(`matype=0`)다. | 18.5 (48%) |
| `cciSeries` | **항상 0 이다.** 분자가 `sum/period - sma` 인데 `sma` 가 `sum/period` 라서 늘 0이 된다. | 246 (100%) |

> `cciSeries` 는 계산식이 다른 게 아니라 **버그**다. 다만 값을 바꾸면 기존 백테스트 결과가
> 달라지므로 손대지 않았다. CCI 가 필요하면 `TALIB:CCI` 를 쓸 것. 기존 CCI 를 조건으로 쓴 전략은
> 사실상 "조건이 항상 0" 이었다는 뜻이라, 다시 확인해 볼 필요가 있다.

---

## 자바에서 쓰기

```java
import backtest.engine.talib.Ta;

double[] high = Ta.high(bars), low = Ta.low(bars), close = Ta.close(bars);

double[] willr = Ta.WILLR(high, low, close, 14);
var macd = Ta.MACD(close, 12, 26, 9);   // macd(), macdsignal(), macdhist()
int[] engulfing = Ta.CDLENGULFING(Ta.open(bars), high, low, close);

int warmup = Ta.lookback("WILLR", 14);  // 13
```

파이썬으로 옮기면 그대로다.

```python
willr = talib.WILLR(high, low, close, timeperiod=14)
macd, macdsignal, macdhist = talib.MACD(close, 12, 26, 9)
engulfing = talib.CDLENGULFING(open, high, low, close)
```

메서드 이름이 대문자인 건 자바 관례에 어긋나지만 의도한 것이다. 파이썬 코드와 한 글자씩
대응해야 옮겨 적을 때 틀리지 않는다.

---

## 전략 빌더(UI)에서 고르기

전략 위저드의 **진입 / 청산 / 필터** 규칙에서 카테고리 드롭다운에 `TA-Lib …` 항목이 있다.

| 카테고리 | 내용 |
|---|---|
| TA-Lib 이동평균·밴드 | SMA, EMA, WMA, DEMA, TEMA, TRIMA, KAMA, T3, BBANDS, SAR … |
| TA-Lib 모멘텀 | WILLR, MFI, ADX, ADXR, AROON, CMO, MOM, PPO, TRIX, ULTOSC, STOCHRSI … |
| TA-Lib 변동성 | ATR, NATR, TRANGE |
| TA-Lib 거래량 | AD, ADOSC, OBV |
| TA-Lib 캔들패턴 | CDL* 61종 |
| TA-Lib 통계 / 사이클 / 가격변환 / 수학 함수 | 나머지 |

고르면 규칙이 이렇게 저장된다.

```json
{
  "indicator": "TALIB:WILLR",
  "params": { "timeperiod": 14 },
  "condition": "<",
  "value": -80
}
```

- `indicator` 는 `TALIB:함수명`. 출력이 여러 개면 `TALIB:MACD.macdhist` 처럼 출력 이름을 붙인다.
- `params` 의 키는 **TA-Lib 인자 이름 그대로**다 (`timeperiod`, `fastperiod`, `matype` …).
  그래서 위 JSON 을 보고 `talib.WILLR(high, low, close, timeperiod=14) < -80` 으로 바로 옮길 수 있다.
- 캔들패턴은 값이 0 / +100 / -100 뿐이라 조건이 `> 0`(강세) / `< 0`(약세) 두 가지다.

**접두어 `TALIB:` 가 없는 기존 지표 이름(`RSI`, `ADX`, `CCI` …)은 예전 계산식 그대로다.**
위의 차이 표에 해당하는 지표라면 파이썬으로 옮겼을 때 값이 다르다.

UI 목록은 손으로 적은 게 아니라 `frontend/src/config/talibIndicators.ts` 에 생성된 것이고,
그 파일은 TA-Lib 자체에서 뽑는다. 백엔드는 같은 목록을 `GET /api/talib/functions` 로도 준다.

---

## 다시 만들기

TA-Lib 버전을 올렸거나 함수를 추가했으면 아래를 순서대로 돌린다.
파이썬에 `TA-Lib` 패키지가 필요하다 (`pip install TA-Lib`).

```bash
python tools/talib/gen_input.py      # 고정 입력 데이터 (400봉 + 패턴용 4335봉)
python tools/talib/gen_expected.py   # TA-Lib 기대값 (테스트의 정답지)
python tools/talib/gen_registry.py   # 함수 목록 -> 백엔드 JSON + 프론트 TS
python tools/talib/gen_docs.py       # docs/TALIB_FUNCTIONS.md
./mvnw -o test -Dtest=TaLibParityTest
```

### 기대값 다시 만들기

`gen_expected.py` 가 만드는 `src/test/resources/talib/expected_*.txt` 가 테스트의 정답지다.
**직접 편집하면 안 된다.** 테스트가 깨졌을 때 정답지를 고치면 검증이 사라진다.

입력 데이터에 대해 하나 짚어둘 것: 캔들패턴 14종(`CDLABANDONEDBABY`, `CDLMATHOLD`,
`CDL3STARSINSOUTH` 등)은 무작위 시세에서 **한 번도 나오지 않는다.** 그러면 기대값이 전부 0 이라
테스트가 아무것도 검증하지 못한다. 그래서 `gen_input.py` 의 `INJECTED` 에 해당 패턴이 성립하는
봉 배열을 손으로 만들어 붙여 두었다. 패턴을 손대면 이쪽도 같이 확인할 것.
