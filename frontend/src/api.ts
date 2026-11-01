const API_BASE = '/api';

async function fetchApi<T>(path: string, options?: RequestInit): Promise<T> {
  const res = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...options?.headers,
    },
  });
  if (!res.ok) {
    const err = await res.json().catch(() => ({}));
    throw new Error((err as { message?: string }).message || res.statusText);
  }
  return res.json();
}

export const api = {
  getStrategies: () => fetchApi<import('./types').StrategyInfoDto[]>(`/strategies`),

  searchSymbols: (q: string) =>
    fetchApi<import('./types').SymbolInfo[]>(`/symbols/search?q=${encodeURIComponent(q)}`),
  getSymbols: () => fetchApi<import('./types').SymbolInfo[]>(`/symbols`),

  getUserStrategies: () => fetchApi<import('./types').StrategyInfoDto[]>(`/strategies/user`),

  /**
   * 전략의 진입/청산 규칙을 파이썬이 읽는 JSON 으로 받는다 ("파이썬용 규칙 복사").
   * 옮길 수 없는 규칙이 있으면 400 과 함께 이유가 온다 — 조용히 빠지지 않는다.
   */
  getPythonRules: (id: string) =>
    fetchApi<import('./types').PythonRuleExport>(
      `/strategies/user/${encodeURIComponent(id)}/python-rules`
    ),
  getUserStrategy: (id: string) =>
    fetchApi<import('./types').UserStrategyDefinition>(`/strategies/user/${encodeURIComponent(id)}`),
  saveUserStrategy: (body: import('./types').UserStrategyRequestDto) =>
    fetchApi<import('./types').UserStrategyDefinition>(`/strategies/user`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  updateUserStrategy: (id: string, body: import('./types').UserStrategyRequestDto) =>
    fetchApi<import('./types').UserStrategyDefinition>(`/strategies/user/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: JSON.stringify(body),
    }),
  deleteUserStrategy: (id: string) =>
    fetch(`${API_BASE}/strategies/user/${encodeURIComponent(id)}`, { method: 'DELETE' }).then((r) => {
      if (!r.ok) throw new Error(r.statusText);
    }),

  // ─── 시그널 (Signals) ───
  getSignals: () => fetchApi<import('./types').SignalDefinition[]>(`/signals`),
  getSignal: (id: string) =>
    fetchApi<import('./types').SignalDefinition>(`/signals/${encodeURIComponent(id)}`),
  saveSignal: (body: import('./types').SignalRequestDto) =>
    fetchApi<import('./types').SignalDefinition>(`/signals`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  updateSignal: (id: string, body: import('./types').SignalRequestDto) =>
    fetchApi<import('./types').SignalDefinition>(`/signals/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: JSON.stringify(body),
    }),
  deleteSignal: (id: string) =>
    fetch(`${API_BASE}/signals/${encodeURIComponent(id)}`, { method: 'DELETE' }).then((r) => {
      if (!r.ok) throw new Error(r.statusText);
    }),
  scanSignals: (body: import('./types').SignalScanRequestDto) =>
    fetchApi<import('./types').SignalScanResultDto>(`/signals/scan`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  runBacktest: (body: import('./types').SingleMarketBacktestRequestDto) =>
    fetchApi<import('./types').BacktestResponseDto>(`/backtest`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  runEventDrivenBacktest: (body: import('./types').EventDrivenBacktestRequestDto) =>
    fetchApi<import('./types').EventDrivenBacktestResponseDto>(`/backtest/event-driven`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  analyzeBenchmark: (body: import('./types').BenchmarkAnalyzeRequestDto) =>
    fetchApi<import('./types').BenchmarkAnalyzeResponseDto>(`/benchmark/analyze`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  runModelBacktest: (body: import('./types').ModelBacktestRequestDto) =>
    fetchApi<import('./types').ModelBacktestResponseDto>(`/model/backtest`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  getLatestQuote: (symbol: string) =>
    fetchApi<{ symbol: string; date: string | null; close: number; changePct: number }>(
      `/quote/latest?symbol=${encodeURIComponent(symbol)}`
    ),
  getQuoteHistory: (symbol: string, start: string, end: string) =>
    fetchApi<Array<{ date: string; close: number }>>(
      `/quote/history?symbol=${encodeURIComponent(symbol)}&start=${start}&end=${end}`
    ),
  getPriceAt: (symbol: string, date: string) =>
    fetchApi<{ symbol: string; date: string | null; close: number }>(
      `/quote/priceAt?symbol=${encodeURIComponent(symbol)}&date=${date}`
    ),

  analyzeBenchmarkBySymbol: (body: {
    strategyEquityCurve: number[];
    benchmarkSymbol: string;
    timeframe: string;
    startDate: string;
    endDate: string;
  }) =>
    fetchApi<import('./types').BenchmarkAnalyzeResponseDto>(`/benchmark/analyzeSymbol`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  runCompare: (body: import('./types').BacktestCompareRequestDto) =>
    fetchApi<import('./types').BacktestCompareResponseDto>(`/backtest/compare`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  runMultiSymbolBacktest: (body: import('./types').MultiSymbolBacktestRequestDto) =>
    fetchApi<import('./types').MultiSymbolBacktestResponseDto>(`/backtest/multi-symbol`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  submitBacktest: (body: import('./types').BacktestRequestDto) =>
    fetchApi<import('./types').JobSubmitResponseDto>(`/jobs/backtest`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  submitCompare: (body: import('./types').BacktestCompareRequestDto) =>
    fetchApi<import('./types').JobSubmitResponseDto>(`/jobs/compare`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  getJobStatus: (jobId: string) =>
    fetchApi<import('./types').JobStatusResponseDto>(`/jobs/${jobId}`),

  getJobResult: (jobId: string) =>
    fetch(`${API_BASE}/jobs/${jobId}/result`).then(async (r) => {
      if (!r.ok) throw new Error(await r.text());
      return r.json();
    }),

  getJobError: (jobId: string) =>
    fetchApi<{ message: string }>(`/jobs/${jobId}/error`),

  runOptimization: (body: import('./types').OptimizationRequestDto) =>
    fetchApi<import('./types').OptimizationResponseDto>(`/optimization`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  runPortfolioBacktest: (body: import('./types').PortfolioBacktestRequestDto) =>
    fetchApi<import('./types').PortfolioBacktestResponseDto>(`/portfolio/backtest`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  runWalkForward: (body: import('./types').WalkForwardRequestDto) =>
    fetchApi<import('./types').WalkForwardResponseDto>(`/walkforward`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  getUniverseSectors: () =>
    fetchApi<string[]>(`/universe/sectors`),

  getIndustries: (sector?: string) =>
    fetchApi<import('./types').IndustryDto[]>(
      sector ? `/universe/industries?sector=${encodeURIComponent(sector)}` : `/universe/industries`
    ),
  // Virtual ETF 미리보기 제거(요구사항)
  // - 수정 전: virtual-etf/preview API 호출 함수(get/post) 제공
  // - 수정 후: 프론트에서 더 이상 미리보기 호출을 하지 않으므로 API wrapper를 제거한다.

  resolveUniverse: (body: {
    universe: import('./types').UniverseDto;
    valuationFilters?: import('./types').ValuationFilterItem[];
    valuationCombine?: string;
    valuationStrategyGroups?: import('./types').ValuationStrategyGroup[];
    startDate?: string;
    endDate?: string;
  }) =>
    fetchApi<{ resolvedSymbols: string[] }>(`/universe/resolve`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  validateCsv: (csv: string) =>
    fetchApi<import('./types').ValidationSummaryDto>(`/bars/validate`, {
      method: 'POST',
      body: JSON.stringify({ csv }),
    }),

  generateReport: (result: import('./types').BacktestResponseDto, bars?: import('./types').BarDto[]) =>
    fetch(`${API_BASE}/report`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ result, bars }),
    }).then(async (r) => {
      if (!r.ok) throw new Error(await r.text());
      return r.text();
    }),

  // ─── 실매매 (Trading) ───────────────────────────────────────
  getTradingStatus: () => fetchApi<import('./types').TradingStatus>(`/trading/status`),
  getTradingBalance: (exchange = 'NASD') =>
    fetchApi<import('./types').TradingHolding[]>(`/trading/balance?exchange=${encodeURIComponent(exchange)}`),
  getTradingProposals: (pendingOnly = false) =>
    fetchApi<import('./types').OrderProposalDto[]>(`/trading/proposals?pendingOnly=${pendingOnly}`),
  createTradingProposal: (body: import('./types').CreateProposalRequest) =>
    fetchApi<import('./types').OrderProposalDto>(`/trading/proposals`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  approveTradingProposal: (id: string) =>
    fetchApi<import('./types').OrderProposalDto>(`/trading/proposals/${encodeURIComponent(id)}/approve`, {
      method: 'POST',
    }),
  getCandles: (symbol: string, timeframe = 'D1', days = 200) =>
    fetchApi<import('./types').CandleResponse>(
      `/quote/candles?symbol=${encodeURIComponent(symbol)}&timeframe=${timeframe}&days=${days}`
    ),
  getTradingExecutions: (symbol?: string) =>
    fetchApi<import('./types').OrderProposalDto[]>(
      `/trading/executions${symbol ? `?symbol=${encodeURIComponent(symbol)}` : ''}`
    ),
  getAutoTradeState: () =>
    fetchApi<Record<string, import('./types').AutoTradeEntry>>(`/trading/auto-trade`),
  setAutoTrade: (symbol: string, enabled: boolean, strategyId?: string) =>
    fetchApi<Record<string, import('./types').AutoTradeEntry>>(`/trading/auto-trade`, {
      method: 'POST',
      body: JSON.stringify({ symbol, enabled, strategyId }),
    }),
  createProposalsFromStrategy: (body: import('./types').FromStrategyRequest) =>
    fetchApi<import('./types').StrategyProposalResult>(`/trading/proposals/from-strategy`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  rejectTradingProposal: (id: string) =>
    fetchApi<import('./types').OrderProposalDto>(`/trading/proposals/${encodeURIComponent(id)}/reject`, {
      method: 'POST',
    }),

  // ─── 집행 (파이썬 집행기 연동) ───
  // 브라우저는 집행기를 직접 부르지 않는다. 여기 경로는 전부 자바이고, 자바가
  // 서버에서 집행기를 대신 부른다 — 그래야 집행기 토큰이 브라우저로 내려가지 않는다.

  /** 집행기가 살아 있는가. 꺼져 있어도 200 이며 reachable=false 로 온다. */
  getExecutorHealth: () => fetchApi<import('./types').ExecutorHealth>(`/execution/health`),
  getExecutorSession: () => fetchApi<import('./types').ExecutorSession>(`/execution/session`),
  getExecutorPresets: () => fetchApi<unknown>(`/execution/presets`),
  getExecutorGroups: () => fetchApi<unknown>(`/execution/groups`),
  getExecutorOrders: () => fetchApi<unknown>(`/execution/orders`),
  getExecutorPortfolio: () => fetchApi<unknown>(`/execution/portfolio`),

  /**
   * 전략을 백테스트해서 집행기 프리셋으로 만든다.
   *
   * 주문을 내지 않는다. 다만 성공하면 그 프리셋이 자동매매에 들어갈 자격을 얻는다 —
   * 실제로 돌리는 것은 사람이 집행기 화면에서 한다.
   */
  pushToExecutor: (body: import('./types').ExecutionPushRequest) =>
    fetchApi<import('./types').ExecutionPushResult>(`/execution/push`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  // ─── 집행 콘솔 (파이썬 집행기 미러링) ───
  //
  // 브라우저 → 자바 → 집행기. 게이트는 전부 집행기(파이썬) 서버에 있고 여기서 끌 수 없다.
  // 부를 수 있는 경로는 자바 PythonExecutorClient 의 READ_ALLOWED / WRITE_ALLOWED 가 정한다.

  /** 집행기 조회. `path` 는 집행기 기준 경로에서 `/api/` 를 뺀 것 (예: `session`). */
  executorRead: <T = unknown>(path: string) => fetchApi<T>(`/execution/read/${path}`),

  /** ★ 집행기 쓰기. 주문·자동매매 시작이 이 통로로 간다. */
  executorWrite: <T = unknown>(path: string, body: unknown = {}) =>
    fetchApi<T>(`/execution/write/${path}`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  // ─── AI 데스크 ───
  // 결재선: 리서치(AI) → 리스크(AI) → PM(AI) → ★CIO(사람) → 집행기.
  // decide/send 는 사람만 누르는 경로다 — 에이전트가 부르는 곳이 아니다.

  getDeskStatus: () => fetchApi<import('./types').DeskStatus>(`/desk/status`),
  getIdeas: () => fetchApi<import('./types').InvestmentIdea[]>(`/desk/ideas`),
  getIdea: (id: string) =>
    fetchApi<import('./types').InvestmentIdea>(`/desk/ideas/${encodeURIComponent(id)}`),

  /** 리서치 AI 가 아이디어를 만든다. brief 로 방향을 줄 수 있다. */
  researchIdea: (brief?: string) =>
    fetchApi<import('./types').InvestmentIdea>(`/desk/ideas`, {
      method: 'POST',
      body: JSON.stringify({ brief: brief ?? '' }),
    }),
  reviewIdeaRisk: (id: string) =>
    fetchApi<import('./types').InvestmentIdea>(`/desk/ideas/${encodeURIComponent(id)}/risk`, {
      method: 'POST',
    }),
  reviewIdeaPm: (id: string) =>
    fetchApi<import('./types').InvestmentIdea>(`/desk/ideas/${encodeURIComponent(id)}/pm`, {
      method: 'POST',
    }),

  /** ★ 사람의 최종 결정. */
  decideIdea: (id: string, approve: boolean, note: string) =>
    fetchApi<import('./types').InvestmentIdea>(`/desk/ideas/${encodeURIComponent(id)}/decide`, {
      method: 'POST',
      body: JSON.stringify({ approve, note }),
    }),
  /** 승인된 아이디어를 집행기로. 주문은 나가지 않는다. */
  sendIdeaToExecutor: (id: string) =>
    fetchApi<import('./types').InvestmentIdea>(`/desk/ideas/${encodeURIComponent(id)}/send`, {
      method: 'POST',
    }),

  subscribeProgress: (jobId: string, onEvent: (e: import('./types').ProgressEvent) => void) => {
    const es = new EventSource(`${API_BASE}/jobs/${jobId}/progress`);
    es.addEventListener('progress', (ev) => {
      const data = JSON.parse((ev as MessageEvent).data);
      onEvent(data);
    });
    es.addEventListener('complete', (ev) => {
      const data = JSON.parse((ev as MessageEvent).data);
      onEvent(data);
      es.close();
    });
    es.onerror = () => es.close();
    return () => es.close();
  },
};
