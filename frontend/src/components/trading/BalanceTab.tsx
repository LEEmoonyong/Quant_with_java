import { useCallback, useEffect, useMemo, useState } from 'react';
import { PieChart, Pie, Cell, ResponsiveContainer, Tooltip, Legend } from 'recharts';
import { api } from '../../api';
import { useToast } from '../ui/Toast';
import type { TradingHolding, OrderProposalDto, AutoTradeEntry, StrategyInfoDto } from '../../types';

const PIE_COLORS = ['#3b82f6', '#ef4444', '#10b981', '#f59e0b', '#8b5cf6', '#ec4899', '#14b8a6', '#f97316'];

export function BalanceTab() {
  const [holdings, setHoldings] = useState<TradingHolding[]>([]);
  const [executions, setExecutions] = useState<OrderProposalDto[]>([]);
  const [autoTrade, setAutoTrade] = useState<Record<string, AutoTradeEntry>>({});
  const [strategies, setStrategies] = useState<StrategyInfoDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [month, setMonth] = useState(() => {
    const d = new Date();
    return { year: d.getFullYear(), month: d.getMonth() };
  });
  const toast = useToast();

  const refresh = useCallback(async () => {
    setLoading(true);
    try {
      const [h, e, a] = await Promise.all([
        api.getTradingBalance('NASD').catch(() => []),
        api.getTradingExecutions().catch(() => []),
        api.getAutoTradeState().catch(() => ({})),
      ]);
      setHoldings(h);
      setExecutions(e);
      setAutoTrade(a);
    } catch (err) {
      toast.error(err instanceof Error ? err.message : '잔고 로드 실패');
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    refresh();
    api.getUserStrategies().then(setStrategies).catch(() => { /* 전략 없어도 동작 */ });
  }, [refresh]);

  const totalEval = holdings.reduce((s, h) => s + h.evalAmount, 0);
  const totalPnl = holdings.reduce((s, h) => s + h.profitLoss, 0);

  const pieData = useMemo(
    () => holdings
      .filter((h) => h.evalAmount > 0)
      .map((h) => ({ name: h.symbol, value: h.evalAmount })),
    [holdings]
  );

  /** 자동매매 대상 종목 = 보유 종목 ∪ 이미 등록된 종목 */
  const autoTradeSymbols = useMemo(() => {
    const set = new Set<string>(holdings.map((h) => h.symbol));
    Object.keys(autoTrade).forEach((s) => set.add(s));
    return Array.from(set).filter(Boolean).sort();
  }, [holdings, autoTrade]);

  const toggleAuto = async (symbol: string, next: boolean) => {
    try {
      const updated = await api.setAutoTrade(symbol, next, autoTrade[symbol]?.strategyId ?? undefined);
      setAutoTrade(updated);
      toast.success(`${symbol} 자동매매 ${next ? 'ON' : 'OFF'}`);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '변경 실패');
    }
  };

  const changeAutoStrategy = async (symbol: string, strategyId: string) => {
    try {
      const updated = await api.setAutoTrade(symbol, autoTrade[symbol]?.enabled ?? false, strategyId);
      setAutoTrade(updated);
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '변경 실패');
    }
  };

  // ─── 캘린더: 날짜별 매매 실적 ───
  const byDate = useMemo(() => {
    const m: Record<string, { count: number; amount: number }> = {};
    executions.forEach((p) => {
      const d = (p.decidedAt ?? p.createdAt ?? '').slice(0, 10);
      if (!d) return;
      if (!m[d]) m[d] = { count: 0, amount: 0 };
      m[d].count += 1;
      // 매수는 지출(-), 매도는 수입(+)
      m[d].amount += (p.side === 'BUY' ? -1 : 1) * p.estimatedAmount;
    });
    return m;
  }, [executions]);

  const calendarCells = useMemo(() => {
    const first = new Date(month.year, month.month, 1);
    const startDow = first.getDay();
    const daysInMonth = new Date(month.year, month.month + 1, 0).getDate();
    const cells: Array<{ day: number | null; key: string }> = [];
    for (let i = 0; i < startDow; i++) cells.push({ day: null, key: `pad-${i}` });
    for (let d = 1; d <= daysInMonth; d++) {
      const key = `${month.year}-${String(month.month + 1).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
      cells.push({ day: d, key });
    }
    return cells;
  }, [month]);

  const shiftMonth = (delta: number) => {
    setMonth((m) => {
      const d = new Date(m.year, m.month + delta, 1);
      return { year: d.getFullYear(), month: d.getMonth() };
    });
  };

  if (loading) {
    return <div className="card" style={{ color: 'var(--text-muted)' }}>잔고 불러오는 중...</div>;
  }

  return (
    <div className="flex flex-col gap-3">
      {/* 요약 */}
      <div className="card">
        <div className="flex flex-wrap items-center gap-6">
          <div>
            <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>총 평가금액</div>
            <div style={{ fontSize: '1.4rem', fontWeight: 700 }}>${totalEval.toLocaleString(undefined, { maximumFractionDigits: 2 })}</div>
          </div>
          <div>
            <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>평가손익</div>
            <div style={{ fontSize: '1.4rem', fontWeight: 700, color: totalPnl >= 0 ? '#ef4444' : '#3b82f6' }}>
              {totalPnl >= 0 ? '+' : ''}{totalPnl.toLocaleString(undefined, { maximumFractionDigits: 2 })}
            </div>
          </div>
          <div>
            <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>보유 종목</div>
            <div style={{ fontSize: '1.4rem', fontWeight: 700 }}>{holdings.length}</div>
          </div>
          <button type="button" onClick={refresh} style={{ marginLeft: 'auto', padding: '6px 14px' }}>
            새로고침
          </button>
        </div>
      </div>

      <div className="flex flex-wrap gap-3">
        {/* 포지션 비중 파이 */}
        <div className="card" style={{ flex: '1 1 320px', minWidth: 300 }}>
          <h3 style={{ marginTop: 0 }}>포지션 비중</h3>
          {pieData.length === 0 ? (
            <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>보유 종목이 없습니다.</p>
          ) : (
            <div style={{ width: '100%', height: 260 }}>
              <ResponsiveContainer>
                <PieChart>
                  <Pie data={pieData} dataKey="value" nameKey="name" cx="50%" cy="50%"
                       outerRadius={90} label={(e) => `${e.name} ${((e.percent ?? 0) * 100).toFixed(0)}%`}>
                    {pieData.map((_, i) => (
                      <Cell key={i} fill={PIE_COLORS[i % PIE_COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip formatter={(v: number) => `$${v.toLocaleString()}`} />
                  <Legend />
                </PieChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>

        {/* 보유 종목 + 등락률 */}
        <div className="card" style={{ flex: '2 1 420px', minWidth: 340 }}>
          <h3 style={{ marginTop: 0 }}>보유 종목</h3>
          {holdings.length === 0 ? (
            <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>
              보유 중인 해외주식이 없습니다.
            </p>
          ) : (
            <div style={{ overflowX: 'auto' }}>
              <table style={{ width: '100%', fontSize: '0.9rem', borderCollapse: 'collapse' }}>
                <thead>
                  <tr style={{ textAlign: 'right', color: 'var(--text-muted)' }}>
                    <th style={{ textAlign: 'left', padding: 6 }}>종목</th>
                    <th style={{ padding: 6 }}>수량</th>
                    <th style={{ padding: 6 }}>평단</th>
                    <th style={{ padding: 6 }}>현재가</th>
                    <th style={{ padding: 6 }}>등락률</th>
                    <th style={{ padding: 6 }}>평가액</th>
                  </tr>
                </thead>
                <tbody>
                  {holdings.map((h) => {
                    const rate = h.avgPrice > 0 ? (h.currentPrice / h.avgPrice - 1) * 100 : 0;
                    return (
                      <tr key={h.symbol} style={{ textAlign: 'right', borderTop: '1px solid var(--border)' }}>
                        <td style={{ textAlign: 'left', padding: 6 }}>
                          <strong>{h.symbol}</strong>
                          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>{h.name}</div>
                        </td>
                        <td style={{ padding: 6 }}>{h.quantity}</td>
                        <td style={{ padding: 6 }}>${h.avgPrice.toFixed(2)}</td>
                        <td style={{ padding: 6 }}>${h.currentPrice.toFixed(2)}</td>
                        <td style={{ padding: 6, color: rate >= 0 ? '#ef4444' : '#3b82f6', fontWeight: 600 }}>
                          {rate >= 0 ? '+' : ''}{rate.toFixed(2)}%
                        </td>
                        <td style={{ padding: 6 }}>${h.evalAmount.toLocaleString()}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>

      {/* 종목별 자동매매 on/off */}
      <div className="card">
        <h3 style={{ marginTop: 0 }}>종목별 자동매매</h3>
        <p style={{ fontSize: '0.85rem', color: 'var(--text-muted)', marginBottom: 10 }}>
          ON으로 두면 자동매매 대상으로 표시됩니다. <strong>다만 주문은 여전히 승인이 필요합니다</strong>
          (전역 전송 차단 스위치가 우선합니다).
        </p>
        <AutoTradeAdder onAdd={(s) => toggleAuto(s, true)} />
        {autoTradeSymbols.length === 0 ? (
          <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem', marginTop: 10 }}>
            등록된 종목이 없습니다. 위에서 티커를 추가하세요.
          </p>
        ) : (
          <div className="flex flex-col gap-2" style={{ marginTop: 10 }}>
            {autoTradeSymbols.map((s) => {
              const on = autoTrade[s]?.enabled ?? false;
              return (
                <div key={s} className="flex flex-wrap items-center gap-3"
                     style={{ border: '1px solid var(--border)', borderRadius: 10, padding: '8px 14px' }}>
                  <strong style={{ minWidth: 60 }}>{s}</strong>
                  <select value={autoTrade[s]?.strategyId ?? ''}
                          onChange={(e) => changeAutoStrategy(s, e.target.value)}
                          style={{ minWidth: 180 }}>
                    <option value="">전략 선택 안 함</option>
                    {strategies.map((st) => (
                      <option key={st.id} value={st.id}>{st.name}</option>
                    ))}
                  </select>
                  <button type="button" onClick={() => toggleAuto(s, !on)}
                          style={{
                            marginLeft: 'auto',
                            padding: '6px 16px',
                            background: on ? '#10b981' : 'var(--surface-hover)',
                            color: on ? 'white' : 'var(--text-muted)',
                            fontWeight: 600,
                          }}>
                    {on ? 'ON' : 'OFF'}
                  </button>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* 캘린더 */}
      <div className="card">
        <div className="flex items-center gap-3" style={{ marginBottom: 10 }}>
          <h3 style={{ margin: 0 }}>매매 캘린더</h3>
          <div style={{ marginLeft: 'auto', display: 'flex', alignItems: 'center', gap: 8 }}>
            <button type="button" onClick={() => shiftMonth(-1)} style={{ padding: '4px 10px' }}>◀</button>
            <span style={{ minWidth: 90, textAlign: 'center' }}>
              {month.year}년 {month.month + 1}월
            </span>
            <button type="button" onClick={() => shiftMonth(1)} style={{ padding: '4px 10px' }}>▶</button>
          </div>
        </div>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(7, 1fr)', gap: 4 }}>
          {['일', '월', '화', '수', '목', '금', '토'].map((d) => (
            <div key={d} style={{ textAlign: 'center', fontSize: '0.8rem', color: 'var(--text-muted)', padding: 4 }}>
              {d}
            </div>
          ))}
          {calendarCells.map((c) => {
            const rec = c.day ? byDate[c.key] : undefined;
            return (
              <div key={c.key}
                   style={{
                     minHeight: 62,
                     border: '1px solid var(--border)',
                     borderRadius: 8,
                     padding: 4,
                     background: c.day ? 'transparent' : 'transparent',
                     opacity: c.day ? 1 : 0.25,
                   }}>
                {c.day && (
                  <>
                    <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>{c.day}</div>
                    {rec && (
                      <div style={{ fontSize: '0.75rem', marginTop: 2 }}>
                        <div style={{ color: 'var(--text-muted)' }}>{rec.count}건</div>
                        <div style={{ color: rec.amount >= 0 ? '#ef4444' : '#3b82f6', fontWeight: 600 }}>
                          {rec.amount >= 0 ? '+' : ''}{rec.amount.toFixed(0)}
                        </div>
                      </div>
                    )}
                  </>
                )}
              </div>
            );
          })}
        </div>
        <p style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: 8 }}>
          체결(전송 완료)된 주문 기준입니다. 매수는 지출(−), 매도는 수입(+)으로 표시합니다.
        </p>
      </div>

      {/* 매매 내역 */}
      <div className="card">
        <h3 style={{ marginTop: 0 }}>매매 내역 ({executions.length})</h3>
        {executions.length === 0 ? (
          <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem' }}>
            체결된 주문이 없습니다. 승인된 주문이 전송되면 여기에 표시됩니다.
          </p>
        ) : (
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', fontSize: '0.85rem', borderCollapse: 'collapse' }}>
              <thead>
                <tr style={{ textAlign: 'left', color: 'var(--text-muted)' }}>
                  <th style={{ padding: 6 }}>일시</th>
                  <th style={{ padding: 6 }}>종목</th>
                  <th style={{ padding: 6 }}>구분</th>
                  <th style={{ padding: 6, textAlign: 'right' }}>수량</th>
                  <th style={{ padding: 6, textAlign: 'right' }}>가격</th>
                  <th style={{ padding: 6, textAlign: 'right' }}>금액</th>
                  <th style={{ padding: 6 }}>주문번호</th>
                </tr>
              </thead>
              <tbody>
                {executions.map((p) => (
                  <tr key={p.id} style={{ borderTop: '1px solid var(--border)' }}>
                    <td style={{ padding: 6, color: 'var(--text-muted)' }}>
                      {(p.decidedAt ?? p.createdAt ?? '').replace('T', ' ').slice(0, 16)}
                    </td>
                    <td style={{ padding: 6 }}><strong>{p.symbol}</strong></td>
                    <td style={{ padding: 6, color: p.side === 'BUY' ? '#ef4444' : '#3b82f6', fontWeight: 600 }}>
                      {p.side === 'BUY' ? '매수' : '매도'}
                    </td>
                    <td style={{ padding: 6, textAlign: 'right' }}>{p.quantity}</td>
                    <td style={{ padding: 6, textAlign: 'right' }}>${p.limitPrice}</td>
                    <td style={{ padding: 6, textAlign: 'right' }}>${p.estimatedAmount.toLocaleString()}</td>
                    <td style={{ padding: 6, color: 'var(--text-muted)' }}>{p.brokerOrderNo ?? '-'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}

function AutoTradeAdder({ onAdd }: { onAdd: (symbol: string) => void }) {
  const [value, setValue] = useState('');
  const submit = () => {
    const s = value.trim().toUpperCase();
    if (!s) return;
    onAdd(s);
    setValue('');
  };
  return (
    <div className="flex gap-2">
      <input type="text" value={value} onChange={(e) => setValue(e.target.value)}
             onKeyDown={(e) => { if (e.key === 'Enter') submit(); }}
             placeholder="티커 추가 (예: AAPL)" style={{ width: 180, padding: '6px 10px' }} />
      <button type="button" onClick={submit} style={{ padding: '6px 14px' }}>추가</button>
    </div>
  );
}
