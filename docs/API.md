# 백테스트 REST API

## 실행 방법

```bash
mvn spring-boot:run
```

서버 시작 후 http://localhost:8080 에서 API 호출 가능.

---

## API 명세

### GET /api/strategies

등록된 전략 목록 조회.

**Response 예시:**
```json
[
  {
    "id": "MA_CROSSOVER",
    "name": "Moving Average Crossover",
    "description": "단기 이동평균이 장기 이동평균을 상향 돌파 시 매수...",
    "paramNames": ["shortPeriod", "longPeriod", "stopLossPct", "takeProfitPct"]
  }
]
```

---

### POST /api/backtest

단일 전략 백테스트 실행.

**Request Body:**
```json
{
  "strategy": {
    "strategyType": "MA_CROSSOVER",
    "params": {
      "shortPeriod": 5,
      "longPeriod": 20,
      "stopLossPct": 0.05,
      "takeProfitPct": 0.15
    }
  },
  "bars": [
    {
      "timestamp": "2024-01-01T09:00:00",
      "open": 100,
      "high": 101,
      "low": 99,
      "close": 100.5,
      "volume": 1000000
    }
  ],
  "config": {
    "initialCapital": 10000000,
    "feeRate": 0.001,
    "slippageRate": 0.0005
  }
}
```

**Response:**
```json
{
  "strategyName": "MaCrossoverStrategy",
  "totalReturn": 2.77,
  "winRate": 57.14,
  "maxDrawdown": 4.79,
  "sharpeRatio": 0.42,
  "tradeCount": 7,
  "equityCurve": [10000000, 10050000, ...]
}
```

---

### POST /api/backtest/compare

여러 전략 비교 실행.

**Request Body:**
```json
{
  "strategies": [
    {
      "strategyType": "MA_CROSSOVER",
      "params": { "shortPeriod": 5, "longPeriod": 20, "stopLossPct": 0.05, "takeProfitPct": 0.15 }
    },
    {
      "strategyType": "RSI_OVERSOLD",
      "params": { "oversold": 30, "overbought": 70, "stopLossPct": 0.05, "takeProfitPct": 0.10 }
    }
  ],
  "bars": [...],
  "config": { "initialCapital": 10000000 }
}
```

**Response:**
```json
{
  "results": [
    {
      "strategyName": "MaCrossoverStrategy",
      "totalReturn": 2.77,
      "winRate": 57.14,
      "maxDrawdown": 4.79,
      "sharpeRatio": 0.42,
      "tradeCount": 7
    },
    {
      "strategyName": "RsiOversoldStrategy",
      "totalReturn": 0.0,
      "winRate": 0.0,
      "maxDrawdown": 0.0,
      "sharpeRatio": 0.0,
      "tradeCount": 0
    }
  ]
}
```

---

## 전략별 params

| strategyType   | params |
|----------------|--------|
| MA_CROSSOVER   | shortPeriod, longPeriod, stopLossPct, takeProfitPct |
| RSI_OVERSOLD   | oversold, overbought, stopLossPct, takeProfitPct |
| BREAKOUT       | lookbackPeriod, stopLossPct, takeProfitPct |
