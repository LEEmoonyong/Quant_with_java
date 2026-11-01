# TA-Lib 함수 목록과 lookback

이 파일은 생성물이다. 고치려면 `python tools/talib/gen_docs.py` 를 다시 실행할 것.

- **lookback** 은 워밍업 길이다. `out[lookback]` 이 첫 유효값이고 그 앞은 NaN
  (정수 출력 함수는 0). 파이썬 `Function(name).lookback` 과 같은 값이다.
- **기본 lookback** 은 아래 기본 파라미터를 그대로 썼을 때의 값이다.
- 자바에서는 `Ta.lookback("WILLR", 14)` 로 조회한다.

총 160개 (파이썬 TA-Lib 이 노출하는 전체 목록에서 MAVP 만 제외).

## 이동평균·밴드 (Overlap Studies) — 17개

| 함수 | 입력 | 파라미터(기본값) | 출력 | lookback | 기본 lookback |
|---|---|---|---|---|---|
| `ACCBANDS` | high, low, close | timeperiod=20 | upperband, middleband, lowerband | timeperiod-1 | 19 |
| `BBANDS` | close | timeperiod=5, nbdevup=2, nbdevdn=2, matype=0 | upperband, middleband, lowerband | MA(timeperiod, matype) 의 lookback | 4 |
| `DEMA` | close | timeperiod=30 | real | (timeperiod-1)*2 | 58 |
| `EMA` | close | timeperiod=30 | real | timeperiod-1 | 29 |
| `HT_TRENDLINE` | close | - | real | 63 | 63 |
| `KAMA` | close | timeperiod=30 | real | timeperiod | 30 |
| `MA` | close | timeperiod=30, matype=0 | real | MA 종류별 lookback | 29 |
| `MAMA` | close | fastlimit=0.5, slowlimit=0.05 | mama, fama | 32 | 32 |
| `MIDPOINT` | close | timeperiod=14 | real | timeperiod-1 | 13 |
| `MIDPRICE` | high, low | timeperiod=14 | real | timeperiod-1 | 13 |
| `SAR` | high, low | acceleration=0.02, maximum=0.2 | real | 1 | 1 |
| `SAREXT` | high, low | startvalue=0, offsetonreverse=0, accelerationinitlong=0.02, accelerationlong=0.02, accelerationmaxlong=0.2, accelerationinitshort=0.02, accelerationshort=0.02, accelerationmaxshort=0.2 | real | 1 | 1 |
| `SMA` | close | timeperiod=30 | real | timeperiod-1 | 29 |
| `T3` | close | timeperiod=5, vfactor=0.7 | real | 6*(timeperiod-1) | 24 |
| `TEMA` | close | timeperiod=30 | real | (timeperiod-1)*3 | 87 |
| `TRIMA` | close | timeperiod=30 | real | timeperiod-1 | 29 |
| `WMA` | close | timeperiod=30 | real | timeperiod-1 | 29 |

## 모멘텀 (Momentum Indicators) — 31개

| 함수 | 입력 | 파라미터(기본값) | 출력 | lookback | 기본 lookback |
|---|---|---|---|---|---|
| `ADX` | high, low, close | timeperiod=14 | real | 2*timeperiod-1 | 27 |
| `ADXR` | high, low, close | timeperiod=14 | real | 3*timeperiod-2 | 40 |
| `APO` | close | fastperiod=12, slowperiod=26, matype=0 | real | MA(max(fast,slow), matype) 의 lookback | 25 |
| `AROON` | high, low | timeperiod=14 | aroondown, aroonup | timeperiod | 14 |
| `AROONOSC` | high, low | timeperiod=14 | real | timeperiod | 14 |
| `BOP` | open, high, low, close | - | real | 0 | 0 |
| `CCI` | high, low, close | timeperiod=14 | real | timeperiod-1 | 13 |
| `CMO` | close | timeperiod=14 | real | timeperiod | 14 |
| `DX` | high, low, close | timeperiod=14 | real | timeperiod | 14 |
| `IMI` | open, close | timeperiod=14 | real | timeperiod-1 | 13 |
| `MACD` | close | fastperiod=12, slowperiod=26, signalperiod=9 | macd, macdsignal, macdhist | (slowperiod-1)+(signalperiod-1) | 33 |
| `MACDEXT` | close | fastperiod=12, fastmatype=0, slowperiod=26, slowmatype=0, signalperiod=9, signalmatype=0 | macd, macdsignal, macdhist | max(MA(fast),MA(slow)) + MA(signal) | 33 |
| `MACDFIX` | close | signalperiod=9 | macd, macdsignal, macdhist | 25+(signalperiod-1) | 33 |
| `MFI` | high, low, close, volume | timeperiod=14 | real | timeperiod | 14 |
| `MINUS_DI` | high, low, close | timeperiod=14 | real | timeperiod | 14 |
| `MINUS_DM` | high, low | timeperiod=14 | real | timeperiod-1 | 13 |
| `MOM` | close | timeperiod=10 | real | timeperiod | 10 |
| `PLUS_DI` | high, low, close | timeperiod=14 | real | timeperiod | 14 |
| `PLUS_DM` | high, low | timeperiod=14 | real | timeperiod-1 | 13 |
| `PPO` | close | fastperiod=12, slowperiod=26, matype=0 | real | MA(max(fast,slow), matype) 의 lookback | 25 |
| `ROC` | close | timeperiod=10 | real | timeperiod | 10 |
| `ROCP` | close | timeperiod=10 | real | timeperiod | 10 |
| `ROCR` | close | timeperiod=10 | real | timeperiod | 10 |
| `ROCR100` | close | timeperiod=10 | real | timeperiod | 10 |
| `RSI` | close | timeperiod=14 | real | timeperiod | 14 |
| `STOCH` | high, low, close | fastk_period=5, slowk_period=3, slowk_matype=0, slowd_period=3, slowd_matype=0 | slowk, slowd | (fastk_period-1)+MA(slowk)+MA(slowd) | 8 |
| `STOCHF` | high, low, close | fastk_period=5, fastd_period=3, fastd_matype=0 | fastk, fastd | (fastk_period-1)+MA(fastd) | 6 |
| `STOCHRSI` | close | timeperiod=14, fastk_period=5, fastd_period=3, fastd_matype=0 | fastk, fastd | timeperiod+(fastk_period-1)+MA(fastd) | 20 |
| `TRIX` | close | timeperiod=30 | real | 3*(timeperiod-1)+1 | 88 |
| `ULTOSC` | high, low, close | timeperiod1=7, timeperiod2=14, timeperiod3=28 | real | max(timeperiod1, timeperiod2, timeperiod3) | 28 |
| `WILLR` | high, low, close | timeperiod=14 | real | timeperiod-1 | 13 |

## 변동성 (Volatility Indicators) — 3개

| 함수 | 입력 | 파라미터(기본값) | 출력 | lookback | 기본 lookback |
|---|---|---|---|---|---|
| `ATR` | high, low, close | timeperiod=14 | real | timeperiod | 14 |
| `NATR` | high, low, close | timeperiod=14 | real | timeperiod | 14 |
| `TRANGE` | high, low, close | - | real | 1 | 1 |

## 거래량 (Volume Indicators) — 3개

| 함수 | 입력 | 파라미터(기본값) | 출력 | lookback | 기본 lookback |
|---|---|---|---|---|---|
| `AD` | high, low, close, volume | - | real | 0 | 0 |
| `ADOSC` | high, low, close, volume | fastperiod=3, slowperiod=10 | real | max(fastperiod,slowperiod)-1 | 9 |
| `OBV` | close, volume | - | real | 0 | 0 |

## 가격변환 (Price Transform) — 5개

| 함수 | 입력 | 파라미터(기본값) | 출력 | lookback | 기본 lookback |
|---|---|---|---|---|---|
| `AVGDEV` | close | timeperiod=14 | real | timeperiod-1 | 13 |
| `AVGPRICE` | open, high, low, close | - | real | 0 | 0 |
| `MEDPRICE` | high, low | - | real | 0 | 0 |
| `TYPPRICE` | high, low, close | - | real | 0 | 0 |
| `WCLPRICE` | high, low, close | - | real | 0 | 0 |

## 통계 (Statistic Functions) — 9개

| 함수 | 입력 | 파라미터(기본값) | 출력 | lookback | 기본 lookback |
|---|---|---|---|---|---|
| `BETA` | high, low | timeperiod=5 | real | timeperiod | 5 |
| `CORREL` | high, low | timeperiod=30 | real | timeperiod-1 | 29 |
| `LINEARREG` | close | timeperiod=14 | real | timeperiod-1 | 13 |
| `LINEARREG_ANGLE` | close | timeperiod=14 | real | timeperiod-1 | 13 |
| `LINEARREG_INTERCEPT` | close | timeperiod=14 | real | timeperiod-1 | 13 |
| `LINEARREG_SLOPE` | close | timeperiod=14 | real | timeperiod-1 | 13 |
| `STDDEV` | close | timeperiod=5, nbdev=1 | real | timeperiod-1 | 4 |
| `TSF` | close | timeperiod=14 | real | timeperiod-1 | 13 |
| `VAR` | close | timeperiod=5, nbdev=1 | real | timeperiod-1 | 4 |

## 사이클 (Cycle Indicators) — 5개

| 함수 | 입력 | 파라미터(기본값) | 출력 | lookback | 기본 lookback |
|---|---|---|---|---|---|
| `HT_DCPERIOD` | close | - | real | 32 | 32 |
| `HT_DCPHASE` | close | - | real | 63 | 63 |
| `HT_PHASOR` | close | - | inphase, quadrature | 32 | 32 |
| `HT_SINE` | close | - | sine, leadsine | 63 | 63 |
| `HT_TRENDMODE` | close | - | integer | 63 | 63 |

## 수학 함수 (Math Transform) — 15개

| 함수 | 입력 | 파라미터(기본값) | 출력 | lookback | 기본 lookback |
|---|---|---|---|---|---|
| `ACOS` | close | - | real | 0 | 0 |
| `ASIN` | close | - | real | 0 | 0 |
| `ATAN` | close | - | real | 0 | 0 |
| `CEIL` | close | - | real | 0 | 0 |
| `COS` | close | - | real | 0 | 0 |
| `COSH` | close | - | real | 0 | 0 |
| `EXP` | close | - | real | 0 | 0 |
| `FLOOR` | close | - | real | 0 | 0 |
| `LN` | close | - | real | 0 | 0 |
| `LOG10` | close | - | real | 0 | 0 |
| `SIN` | close | - | real | 0 | 0 |
| `SINH` | close | - | real | 0 | 0 |
| `SQRT` | close | - | real | 0 | 0 |
| `TAN` | close | - | real | 0 | 0 |
| `TANH` | close | - | real | 0 | 0 |

## 수학 연산 (Math Operators) — 11개

| 함수 | 입력 | 파라미터(기본값) | 출력 | lookback | 기본 lookback |
|---|---|---|---|---|---|
| `ADD` | high, low | - | real | 0 | 0 |
| `DIV` | high, low | - | real | 0 | 0 |
| `MAX` | close | timeperiod=30 | real | timeperiod-1 | 29 |
| `MAXINDEX` | close | timeperiod=30 | integer | timeperiod-1 | 29 |
| `MIN` | close | timeperiod=30 | real | timeperiod-1 | 29 |
| `MININDEX` | close | timeperiod=30 | integer | timeperiod-1 | 29 |
| `MINMAX` | close | timeperiod=30 | min, max | timeperiod-1 | 29 |
| `MINMAXINDEX` | close | timeperiod=30 | minidx, maxidx | timeperiod-1 | 29 |
| `MULT` | high, low | - | real | 0 | 0 |
| `SUB` | high, low | - | real | 0 | 0 |
| `SUM` | close | timeperiod=30 | real | timeperiod-1 | 29 |

## 캔들패턴 (Pattern Recognition) — 61개

| 함수 | 입력 | 파라미터(기본값) | 출력 | lookback | 기본 lookback |
|---|---|---|---|---|---|
| `CDL2CROWS` | open, high, low, close | - | integer | - | 12 |
| `CDL3BLACKCROWS` | open, high, low, close | - | integer | - | 13 |
| `CDL3INSIDE` | open, high, low, close | - | integer | - | 12 |
| `CDL3LINESTRIKE` | open, high, low, close | - | integer | - | 8 |
| `CDL3OUTSIDE` | open, high, low, close | - | integer | - | 3 |
| `CDL3STARSINSOUTH` | open, high, low, close | - | integer | - | 12 |
| `CDL3WHITESOLDIERS` | open, high, low, close | - | integer | - | 12 |
| `CDLABANDONEDBABY` | open, high, low, close | penetration=0.3 | integer | - | 12 |
| `CDLADVANCEBLOCK` | open, high, low, close | - | integer | - | 12 |
| `CDLBELTHOLD` | open, high, low, close | - | integer | - | 10 |
| `CDLBREAKAWAY` | open, high, low, close | - | integer | - | 14 |
| `CDLCLOSINGMARUBOZU` | open, high, low, close | - | integer | - | 10 |
| `CDLCONCEALBABYSWALL` | open, high, low, close | - | integer | - | 13 |
| `CDLCOUNTERATTACK` | open, high, low, close | - | integer | - | 11 |
| `CDLDARKCLOUDCOVER` | open, high, low, close | penetration=0.5 | integer | - | 11 |
| `CDLDOJI` | open, high, low, close | - | integer | - | 10 |
| `CDLDOJISTAR` | open, high, low, close | - | integer | - | 11 |
| `CDLDRAGONFLYDOJI` | open, high, low, close | - | integer | - | 10 |
| `CDLENGULFING` | open, high, low, close | - | integer | - | 2 |
| `CDLEVENINGDOJISTAR` | open, high, low, close | penetration=0.3 | integer | - | 12 |
| `CDLEVENINGSTAR` | open, high, low, close | penetration=0.3 | integer | - | 12 |
| `CDLGAPSIDESIDEWHITE` | open, high, low, close | - | integer | - | 7 |
| `CDLGRAVESTONEDOJI` | open, high, low, close | - | integer | - | 10 |
| `CDLHAMMER` | open, high, low, close | - | integer | - | 11 |
| `CDLHANGINGMAN` | open, high, low, close | - | integer | - | 11 |
| `CDLHARAMI` | open, high, low, close | - | integer | - | 11 |
| `CDLHARAMICROSS` | open, high, low, close | - | integer | - | 11 |
| `CDLHIGHWAVE` | open, high, low, close | - | integer | - | 10 |
| `CDLHIKKAKE` | open, high, low, close | - | integer | - | 5 |
| `CDLHIKKAKEMOD` | open, high, low, close | - | integer | - | 10 |
| `CDLHOMINGPIGEON` | open, high, low, close | - | integer | - | 11 |
| `CDLIDENTICAL3CROWS` | open, high, low, close | - | integer | - | 12 |
| `CDLINNECK` | open, high, low, close | - | integer | - | 11 |
| `CDLINVERTEDHAMMER` | open, high, low, close | - | integer | - | 11 |
| `CDLKICKING` | open, high, low, close | - | integer | - | 11 |
| `CDLKICKINGBYLENGTH` | open, high, low, close | - | integer | - | 11 |
| `CDLLADDERBOTTOM` | open, high, low, close | - | integer | - | 14 |
| `CDLLONGLEGGEDDOJI` | open, high, low, close | - | integer | - | 10 |
| `CDLLONGLINE` | open, high, low, close | - | integer | - | 10 |
| `CDLMARUBOZU` | open, high, low, close | - | integer | - | 10 |
| `CDLMATCHINGLOW` | open, high, low, close | - | integer | - | 6 |
| `CDLMATHOLD` | open, high, low, close | penetration=0.5 | integer | - | 14 |
| `CDLMORNINGDOJISTAR` | open, high, low, close | penetration=0.3 | integer | - | 12 |
| `CDLMORNINGSTAR` | open, high, low, close | penetration=0.3 | integer | - | 12 |
| `CDLONNECK` | open, high, low, close | - | integer | - | 11 |
| `CDLPIERCING` | open, high, low, close | - | integer | - | 11 |
| `CDLRICKSHAWMAN` | open, high, low, close | - | integer | - | 10 |
| `CDLRISEFALL3METHODS` | open, high, low, close | - | integer | - | 14 |
| `CDLSEPARATINGLINES` | open, high, low, close | - | integer | - | 11 |
| `CDLSHOOTINGSTAR` | open, high, low, close | - | integer | - | 11 |
| `CDLSHORTLINE` | open, high, low, close | - | integer | - | 10 |
| `CDLSPINNINGTOP` | open, high, low, close | - | integer | - | 10 |
| `CDLSTALLEDPATTERN` | open, high, low, close | - | integer | - | 12 |
| `CDLSTICKSANDWICH` | open, high, low, close | - | integer | - | 7 |
| `CDLTAKURI` | open, high, low, close | - | integer | - | 10 |
| `CDLTASUKIGAP` | open, high, low, close | - | integer | - | 7 |
| `CDLTHRUSTING` | open, high, low, close | - | integer | - | 11 |
| `CDLTRISTAR` | open, high, low, close | - | integer | - | 12 |
| `CDLUNIQUE3RIVER` | open, high, low, close | - | integer | - | 12 |
| `CDLUPSIDEGAP2CROWS` | open, high, low, close | - | integer | - | 12 |
| `CDLXSIDEGAP3METHODS` | open, high, low, close | - | integer | - | 2 |
