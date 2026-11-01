import { useCallback, useEffect, useState } from 'react';
import { api } from '../../api';
import { useToast } from '../ui/Toast';
import { useConfirm } from '../ui/ConfirmDialog';
import { EmptyState } from '../ui/EmptyState';
import { SkeletonCard } from '../ui/Skeleton';
import type {
  TradingStatus,
  OrderProposalDto,
  CreateProposalRequest,
  ProposalStatus,
  StrategyInfoDto,
  StrategyProposalEvaluation,
} from '../../types';

const STATUS_LABEL: Record<ProposalStatus, string> = {
  PENDING: '승인 대기',
  APPROVED: '승인됨',
  REJECTED: '거부됨',
  SUBMITTED: '전송 완료',
  FAILED: '실패',
};

const STATUS_COLOR: Record<ProposalStatus, string> = {
  PENDING: 'var(--warning, #d97706)',
  APPROVED: 'var(--accent)',
  REJECTED: 'var(--text-muted)',
  SUBMITTED: 'var(--success, #16a34a)',
  FAILED: 'var(--error)',
};

const EMPTY_FORM: CreateProposalRequest = {
  symbol: '',
  exchange: 'NASD',
  side: 'BUY',
  quantity: 1,
  limitPrice: 0,
  reason: '',
};

export function OrderApprovalSection() {
  const [status, setStatus] = useState<TradingStatus | null>(null);
  const [proposals, setProposals] = useState<OrderProposalDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [form, setForm] = useState<CreateProposalRequest>(EMPTY_FORM);
  const [creating, setCreating] = useState(false);
  const [actingId, setActingId] = useState<string | null>(null);
  // 전략 기반 제안 생성
  const [strategies, setStrategies] = useState<StrategyInfoDto[]>([]);
  const [strategyId, setStrategyId] = useState('');
  const [scanSymbols, setScanSymbols] = useState('AAPL, MSFT, NVDA');
  const [scanQuantity, setScanQuantity] = useState(1);
  const [scanning, setScanning] = useState(false);
  const [evaluations, setEvaluations] = useState<StrategyProposalEvaluation[] | null>(null);
  const toast = useToast();
  const { confirm } = useConfirm();

  const refresh = useCallback(() => {
    Promise.all([api.getTradingStatus(), api.getTradingProposals(false)])
      .then(([s, p]) => {
        setStatus(s);
        setProposals(p);
      })
      .catch((e) => toast.error(e instanceof Error ? e.message : '로드 실패'))
      .finally(() => setLoading(false));
  }, [toast]);

  useEffect(() => {
    api.getUserStrategies()
      .then((list) => {
        setStrategies(list);
        if (list.length > 0) setStrategyId((prev) => prev || list[0].id);
      })
      .catch(() => { /* 전략이 없어도 수동 제안은 사용 가능 */ });
  }, []);

  const runStrategyScan = async () => {
    if (!strategyId) {
      toast.error('전략을 선택하세요.');
      return;
    }
    const symbols = scanSymbols.split(',').map((s) => s.trim()).filter(Boolean);
    if (symbols.length === 0) {
      toast.error('종목을 1개 이상 입력하세요.');
      return;
    }
    setScanning(true);
    setEvaluations(null);
    try {
      const r = await api.createProposalsFromStrategy({
        strategyId,
        symbols,
        quantity: scanQuantity,
        exchange: 'NASD',
      });
      setEvaluations(r.evaluations);
      if (r.proposalCount > 0) {
        toast.success(`매수 신호 ${r.proposalCount}건 → 제안 생성됨 (아직 전송 안 됨)`);
      } else {
        toast.info('매수 신호가 있는 종목이 없습니다.');
      }
      refresh();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '신호 평가 실패');
    } finally {
      setScanning(false);
    }
  };

  useEffect(() => {
    refresh();
  }, [refresh]);

  const createProposal = async () => {
    if (!form.symbol.trim()) {
      toast.error('종목코드를 입력하세요.');
      return;
    }
    if (form.quantity <= 0) {
      toast.error('수량은 1 이상이어야 합니다.');
      return;
    }
    if (form.limitPrice <= 0) {
      toast.error('지정가를 입력하세요. (시장가 주문은 지원하지 않습니다)');
      return;
    }
    setCreating(true);
    try {
      await api.createTradingProposal({ ...form, symbol: form.symbol.trim().toUpperCase() });
      toast.success('주문 제안이 생성되었습니다. (아직 전송되지 않음)');
      setForm(EMPTY_FORM);
      refresh();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '제안 생성 실패');
    } finally {
      setCreating(false);
    }
  };

  const approve = async (p: OrderProposalDto) => {
    const envWarning = status?.isReal
      ? '⚠ 실전투자 계좌입니다. 승인하면 실제 주문이 전송되어 실제 돈이 움직입니다.'
      : '모의투자 환경입니다.';
    const blocked = status && !status.tradingEnabled
      ? '\n(현재 주문 전송이 차단되어 있어 전송은 실패 처리됩니다)'
      : '';
    const ok = await confirm({
      title: '주문 승인',
      message: `${p.side === 'BUY' ? '매수' : '매도'} ${p.symbol} ${p.quantity}주 @ $${p.limitPrice}\n예상 금액: $${p.estimatedAmount.toLocaleString()}\n\n${envWarning}${blocked}`,
      confirmLabel: '승인하고 전송',
      danger: true,
    });
    if (!ok) return;
    setActingId(p.id);
    try {
      const r = await api.approveTradingProposal(p.id);
      if (r.status === 'SUBMITTED') toast.success(`주문 접수 완료 (주문번호: ${r.brokerOrderNo})`);
      else toast.error(`${STATUS_LABEL[r.status]}: ${r.resultMessage ?? ''}`);
      refresh();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '승인 실패');
    } finally {
      setActingId(null);
    }
  };

  const reject = async (p: OrderProposalDto) => {
    setActingId(p.id);
    try {
      await api.rejectTradingProposal(p.id);
      toast.success('제안을 거부했습니다.');
      refresh();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '거부 실패');
    } finally {
      setActingId(null);
    }
  };

  if (loading) {
    return (
      <div className="flex flex-col gap-3">
        <SkeletonCard lines={2} />
        <SkeletonCard lines={4} />
      </div>
    );
  }

  const pending = proposals.filter((p) => p.status === 'PENDING');
  const history = proposals.filter((p) => p.status !== 'PENDING');

  return (
    <div className="flex flex-col gap-4">
      <div className="card">
        <h2>실매매 (한국투자증권)</h2>
        <p style={{ fontSize: '0.9rem', color: 'var(--text-secondary)', marginBottom: '0.75rem' }}>
          주문은 <strong>절대 자동으로 전송되지 않습니다.</strong> 제안을 만들고, 아래 목록에서 직접 승인해야 전송됩니다.
        </p>

        {/* 환경 상태 배너 */}
        {!status?.configured ? (
          <div style={bannerStyle('var(--text-muted)')}>
            실매매 미설정 — 환경변수(KIS_APP_KEY / KIS_APP_SECRET / KIS_ACCOUNT_NO)를 설정하고 앱을 재시작하세요.
            자세한 방법: docs/실행방법.md
          </div>
        ) : (
          <div className="flex flex-wrap gap-2">
            <span style={badgeStyle(status.isReal ? 'var(--error)' : 'var(--accent)')}>
              {status.isReal ? '실전투자 (실제 계좌)' : '모의투자'}
            </span>
            <span style={badgeStyle(status.tradingEnabled ? 'var(--warning, #d97706)' : 'var(--text-muted)')}>
              주문 전송 {status.tradingEnabled ? '허용됨' : '차단됨 (KIS_TRADING_ENABLED=false)'}
            </span>
            <span style={badgeStyle('var(--text-muted)')}>
              1회 한도 {status.maxOrderAmount.toLocaleString()}
            </span>
          </div>
        )}
        {status?.isReal && status?.tradingEnabled && (
          <div style={{ ...bannerStyle('var(--error)'), marginTop: 8 }}>
            ⚠ 실전 계좌 + 전송 허용 상태입니다. 승인 시 실제 주문이 체결됩니다.
          </div>
        )}
      </div>

      {/* 전략 신호 → 제안 자동 생성 */}
      <div className="card">
        <h3 style={{ marginTop: 0 }}>전략 신호로 제안 만들기</h3>
        <p style={{ fontSize: '0.85rem', color: 'var(--text-muted)', marginBottom: 10 }}>
          저장된 전략을 최근 시세에 적용해, <strong>매수 신호가 난 종목만</strong> 제안으로 만듭니다.
          여기서도 주문은 전송되지 않습니다.
        </p>
        {strategies.length === 0 ? (
          <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)' }}>
            저장된 전략이 없습니다. [백테스트 → 전략 생성]에서 먼저 전략을 만들어주세요.
          </p>
        ) : (
          <>
            <div className="flex flex-wrap gap-2 items-end">
              <label style={{ ...fieldStyle, minWidth: 200 }}>
                <span style={labelStyle}>전략</span>
                <select value={strategyId} onChange={(e) => setStrategyId(e.target.value)}>
                  {strategies.map((s) => (
                    <option key={s.id} value={s.id}>{s.name}</option>
                  ))}
                </select>
              </label>
              <label style={{ ...fieldStyle, flex: 1, minWidth: 220 }}>
                <span style={labelStyle}>종목 (쉼표로 구분)</span>
                <input type="text" value={scanSymbols}
                       onChange={(e) => setScanSymbols(e.target.value)}
                       placeholder="AAPL, MSFT, NVDA" />
              </label>
              <label style={fieldStyle}>
                <span style={labelStyle}>수량</span>
                <input type="number" min={1} value={scanQuantity}
                       onChange={(e) => setScanQuantity(parseInt(e.target.value) || 1)}
                       style={{ width: 70 }} />
              </label>
              <button type="button" onClick={runStrategyScan} disabled={scanning}
                      style={{ padding: '8px 16px', background: 'var(--accent)', color: 'white' }}>
                {scanning ? '평가 중...' : '신호 평가'}
              </button>
            </div>

            {evaluations && (
              <div style={{ marginTop: 12, overflowX: 'auto' }}>
                <table style={{ width: '100%', fontSize: '0.85rem', borderCollapse: 'collapse' }}>
                  <thead>
                    <tr style={{ color: 'var(--text-muted)', textAlign: 'left' }}>
                      <th style={{ padding: 6 }}>종목</th>
                      <th style={{ padding: 6 }}>신호</th>
                      <th style={{ padding: 6 }}>기준일</th>
                      <th style={{ padding: 6 }}>종가</th>
                      <th style={{ padding: 6 }}>결과</th>
                    </tr>
                  </thead>
                  <tbody>
                    {evaluations.map((ev) => (
                      <tr key={ev.symbol} style={{ borderTop: '1px solid var(--border)' }}>
                        <td style={{ padding: 6 }}><strong>{ev.symbol}</strong></td>
                        <td style={{ padding: 6, color: ev.signal === 'BUY' ? 'var(--success, #16a34a)' : 'var(--text-muted)' }}>
                          {ev.signal}
                        </td>
                        <td style={{ padding: 6, color: 'var(--text-muted)' }}>{ev.lastDate ?? '-'}</td>
                        <td style={{ padding: 6 }}>{ev.lastClose != null ? `$${ev.lastClose.toFixed(2)}` : '-'}</td>
                        <td style={{ padding: 6, color: 'var(--text-muted)' }}>{ev.note}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </>
        )}
      </div>

      {/* 제안 생성 */}
      <div className="card">
        <h3 style={{ marginTop: 0 }}>주문 제안 직접 만들기</h3>
        <p style={{ fontSize: '0.85rem', color: 'var(--text-muted)', marginBottom: 10 }}>
          제안은 목록에 추가만 되고 전송되지 않습니다.
        </p>
        <div className="flex flex-wrap gap-2 items-end">
          <label style={fieldStyle}>
            <span style={labelStyle}>종목코드</span>
            <input type="text" placeholder="AAPL" value={form.symbol}
                   onChange={(e) => setForm({ ...form, symbol: e.target.value })}
                   style={{ width: 100 }} />
          </label>
          <label style={fieldStyle}>
            <span style={labelStyle}>거래소</span>
            <select value={form.exchange}
                    onChange={(e) => setForm({ ...form, exchange: e.target.value })}>
              <option value="NASD">나스닥</option>
              <option value="NYSE">뉴욕</option>
              <option value="AMEX">아멕스</option>
            </select>
          </label>
          <label style={fieldStyle}>
            <span style={labelStyle}>구분</span>
            <select value={form.side}
                    onChange={(e) => setForm({ ...form, side: e.target.value as 'BUY' | 'SELL' })}>
              <option value="BUY">매수</option>
              <option value="SELL">매도</option>
            </select>
          </label>
          <label style={fieldStyle}>
            <span style={labelStyle}>수량</span>
            <input type="number" min={1} value={form.quantity}
                   onChange={(e) => setForm({ ...form, quantity: parseInt(e.target.value) || 0 })}
                   style={{ width: 70 }} />
          </label>
          <label style={fieldStyle}>
            <span style={labelStyle}>지정가 ($)</span>
            <input type="number" min={0} step="0.01" value={form.limitPrice || ''}
                   onChange={(e) => setForm({ ...form, limitPrice: parseFloat(e.target.value) || 0 })}
                   style={{ width: 90 }} />
          </label>
          <label style={{ ...fieldStyle, flex: 1, minWidth: 160 }}>
            <span style={labelStyle}>사유 (선택)</span>
            <input type="text" placeholder="예: PER 저평가 진입" value={form.reason ?? ''}
                   onChange={(e) => setForm({ ...form, reason: e.target.value })} />
          </label>
          <button type="button" onClick={createProposal} disabled={creating}
                  style={{ padding: '8px 16px', background: 'var(--accent)', color: 'white' }}>
            {creating ? '생성 중...' : '제안 추가'}
          </button>
        </div>
        {form.quantity > 0 && form.limitPrice > 0 && (
          <p style={{ fontSize: '0.85rem', color: 'var(--text-muted)', marginTop: 8 }}>
            예상 금액: ${(form.quantity * form.limitPrice).toLocaleString()}
          </p>
        )}
      </div>

      {/* 승인 대기 */}
      <div className="card">
        <h3 style={{ marginTop: 0 }}>승인 대기 ({pending.length})</h3>
        {pending.length === 0 ? (
          <EmptyState title="대기 중인 제안이 없습니다"
                      description="위에서 제안을 만들거나, 전략 신호로 제안을 생성하세요." />
        ) : (
          <div className="flex flex-col gap-2">
            {pending.map((p) => (
              <div key={p.id}
                   className="flex flex-wrap items-center gap-3"
                   style={{ border: '1px solid var(--border)', borderRadius: 10, padding: '10px 14px' }}>
                <span style={{
                  fontWeight: 700,
                  color: p.side === 'BUY' ? 'var(--error)' : 'var(--accent)',
                }}>
                  {p.side === 'BUY' ? '매수' : '매도'}
                </span>
                <strong>{p.symbol}</strong>
                <span>{p.quantity}주 @ ${p.limitPrice}</span>
                <span style={{ color: 'var(--text-muted)' }}>
                  ≈ ${p.estimatedAmount.toLocaleString()}
                </span>
                {p.reason && <span style={{ color: 'var(--text-muted)', fontSize: '0.85rem' }}>“{p.reason}”</span>}
                <span style={{ marginLeft: 'auto', display: 'flex', gap: 8 }}>
                  <button type="button" disabled={actingId === p.id} onClick={() => approve(p)}
                          style={{ padding: '6px 14px', background: 'var(--accent)', color: 'white' }}>
                    승인
                  </button>
                  <button type="button" disabled={actingId === p.id} onClick={() => reject(p)}
                          style={{ padding: '6px 14px' }}>
                    거부
                  </button>
                </span>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* 처리 이력 */}
      {history.length > 0 && (
        <div className="card">
          <h3 style={{ marginTop: 0 }}>처리 이력</h3>
          <div className="flex flex-col gap-1">
            {history.map((p) => (
              <div key={p.id} className="flex flex-wrap items-center gap-3"
                   style={{ padding: '8px 10px', fontSize: '0.9rem', borderTop: '1px solid var(--border)' }}>
                <span style={{ color: STATUS_COLOR[p.status], fontWeight: 600, minWidth: 72 }}>
                  {STATUS_LABEL[p.status]}
                </span>
                <span>{p.side === 'BUY' ? '매수' : '매도'} <strong>{p.symbol}</strong> {p.quantity}주 @ ${p.limitPrice}</span>
                {p.brokerOrderNo && <span style={{ color: 'var(--text-muted)' }}>주문번호 {p.brokerOrderNo}</span>}
                {p.resultMessage && <span style={{ color: 'var(--text-muted)', fontSize: '0.85rem' }}>{p.resultMessage}</span>}
                <span style={{ marginLeft: 'auto', color: 'var(--text-muted)', fontSize: '0.8rem' }}>
                  {p.createdAt?.replace('T', ' ').slice(0, 16)}
                </span>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}

const fieldStyle: React.CSSProperties = { display: 'flex', flexDirection: 'column', gap: 4 };
const labelStyle: React.CSSProperties = { fontSize: '0.8rem', color: 'var(--text-muted)' };

function badgeStyle(color: string): React.CSSProperties {
  return {
    border: `1px solid ${color}`,
    color,
    borderRadius: 999,
    padding: '4px 12px',
    fontSize: '0.85rem',
    fontWeight: 600,
  };
}

function bannerStyle(color: string): React.CSSProperties {
  return {
    border: `1px solid ${color}`,
    color,
    borderRadius: 8,
    padding: '10px 14px',
    fontSize: '0.9rem',
  };
}
