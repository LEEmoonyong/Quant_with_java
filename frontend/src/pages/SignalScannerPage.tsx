import { useEffect, useState } from 'react';
import { api } from '../api';
import { useToast } from '../components/ui/Toast';
import { SectorMultiSelect } from '../components/universe/SectorMultiSelect';
import type { SignalDefinition, SignalScanMatch, SignalScanRequestDto } from '../types';

function fmtMarketCap(v: number): string {
  if (v >= 1e12) return `$${(v / 1e12).toFixed(2)}T`;
  if (v >= 1e9) return `$${(v / 1e9).toFixed(1)}B`;
  if (v >= 1e6) return `$${(v / 1e6).toFixed(1)}M`;
  return `$${v.toFixed(0)}`;
}

export function SignalScannerPage() {
  const toast = useToast();
  const [signals, setSignals] = useState<SignalDefinition[]>([]);
  const [signalId, setSignalId] = useState('');

  // 거래소
  const [allExchanges, setAllExchanges] = useState(true);
  const [nasdaq, setNasdaq] = useState(false);
  const [nyse, setNyse] = useState(false);

  // 섹터
  const [allSectors, setAllSectors] = useState(true);
  const [sectors, setSectors] = useState<string[]>([]);

  const [maxCandidates, setMaxCandidates] = useState(100);
  const [scanning, setScanning] = useState(false);
  const [result, setResult] = useState<{ matches: SignalScanMatch[]; candidateCount: number; scannedCount: number; warnings: string[] } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [scannedAt, setScannedAt] = useState<string | null>(null);

  useEffect(() => {
    api.getSignals().then((list) => {
      setSignals(list);
      if (list.length > 0) setSignalId((cur) => cur || list[0].id);
    }).catch(() => {});
  }, []);

  const toggleAllExchanges = (checked: boolean) => {
    setAllExchanges(checked);
    if (checked) { setNasdaq(false); setNyse(false); }
  };

  const toggleAllSectors = (checked: boolean) => {
    setAllSectors(checked);
    if (checked) setSectors([]);
  };

  const scan = async () => {
    if (!signalId) { setError('시그널을 선택하세요.'); return; }
    // 거래소 결정
    let exchanges: string[] = [];
    if (!allExchanges) {
      if (nasdaq) exchanges.push('NASDAQ');
      if (nyse) exchanges.push('NYSE');
      if (exchanges.length === 0) { setError('증시를 1개 이상 선택하거나 "모든 증시"를 선택하세요.'); return; }
    }
    if (!allSectors && sectors.length === 0) { setError('섹터를 1개 이상 선택하거나 "모든 섹터"를 선택하세요.'); return; }

    setError(null);
    setScanning(true);
    setResult(null);
    try {
      const payload: SignalScanRequestDto = {
        signalId,
        exchanges,
        sectors: allSectors ? [] : sectors,
        maxCandidates,
      };
      const res = await api.scanSignals(payload);
      setResult(res);
      setScannedAt(new Date().toLocaleString('ko-KR'));
      if (res.matches.length === 0) toast.info('매수 신호가 발생한 종목이 없습니다.');
    } catch (e) {
      setError(e instanceof Error ? e.message : '스캔 실패');
    } finally {
      setScanning(false);
    }
  };

  const cardStyle: React.CSSProperties = { background: 'var(--surface-hover)', borderRadius: 8, padding: 14, marginBottom: 14 };

  return (
    <div className="card">
      <h2>시그널 스캐너</h2>
      <p style={{ marginTop: 0, color: 'var(--text-muted)', fontSize: '0.85rem' }}>
        생성한 시그널을 종목들에 적용해, <strong>가장 최근 거래일 종가 기준 매수 신호</strong>가 발생한 종목을 찾습니다. 결과는 시가총액 순으로 정렬됩니다.
      </p>

      {/* 시그널 선택 */}
      <div style={cardStyle}>
        <label style={{ display: 'block', fontSize: '0.8rem', color: 'var(--text-muted)', marginBottom: 6 }}>시그널</label>
        <select value={signalId} onChange={(e) => setSignalId(e.target.value)} style={{ minWidth: 240 }}>
          {signals.length === 0 && <option value="">시그널 없음 — 먼저 생성하세요</option>}
          {signals.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
        </select>
      </div>

      {/* 증시 선택 */}
      <div style={cardStyle}>
        <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 600, marginBottom: 8 }}>증시 선택</label>
        <div style={{ display: 'flex', gap: 16, flexWrap: 'wrap', alignItems: 'center' }}>
          <CheckLabel checked={allExchanges} onChange={toggleAllExchanges} label="모든 증시" strong />
          <CheckLabel checked={nasdaq} onChange={(c) => setNasdaq(c)} label="NASDAQ" disabled={allExchanges} />
          <CheckLabel checked={nyse} onChange={(c) => setNyse(c)} label="NYSE (뉴욕증시)" disabled={allExchanges} />
        </div>
        <p style={{ margin: '8px 0 0', fontSize: '0.72rem', color: 'var(--text-muted)' }}>
          ※ 거래소 분류는 알려진 NASDAQ 상장 종목 기준의 best-effort 분류입니다.
        </p>
      </div>

      {/* 섹터 선택 */}
      <div style={cardStyle}>
        <label style={{ display: 'block', fontSize: '0.85rem', fontWeight: 600, marginBottom: 8 }}>섹터 선택</label>
        <div style={{ marginBottom: 10 }}>
          <CheckLabel checked={allSectors} onChange={toggleAllSectors} label="모든 섹터" strong />
        </div>
        <SectorMultiSelect value={sectors} onChange={setSectors} disabled={allSectors} />
      </div>

      {/* 평가 상한 + 실행 */}
      <div style={{ display: 'flex', gap: 12, alignItems: 'center', flexWrap: 'wrap', marginBottom: 8 }}>
        <label style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>평가 종목 상한 (시총 상위)</label>
        <select value={maxCandidates} onChange={(e) => setMaxCandidates(Number(e.target.value))}>
          <option value={50}>50</option>
          <option value={100}>100</option>
          <option value={200}>200</option>
          <option value={300}>300</option>
        </select>
        <button onClick={scan} disabled={scanning || !signalId} className="bg-accent text-white"
          style={{ padding: '8px 18px', borderRadius: 6, border: 'none', fontWeight: 600, cursor: scanning ? 'wait' : 'pointer' }}>
          {scanning ? '스캔 중…' : '🔍 스캔 실행'}
        </button>
        {scannedAt && !scanning && <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)', marginLeft: 'auto' }}>스캔 시각: {scannedAt}</span>}
      </div>

      {error && (
        <div style={{ marginTop: 8, padding: 8, borderLeft: '3px solid var(--error)', background: 'var(--surface-hover)', borderRadius: 6, fontSize: '0.85rem' }}>
          {error}
        </div>
      )}

      {/* 결과 */}
      {result && (
        <div style={{ marginTop: 16 }}>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center', marginBottom: 10 }}>
            <span style={{ fontSize: '0.85rem', fontWeight: 600 }}>매수 신호 {result.matches.length}종목</span>
            <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
              (후보 {result.candidateCount} · 평가 {result.scannedCount})
            </span>
          </div>
          {result.warnings.length > 0 && (
            <div style={{ padding: 8, marginBottom: 10, background: 'var(--surface-hover)', borderLeft: '3px solid #d29922', borderRadius: 6, fontSize: '0.78rem', color: 'var(--text-muted)' }}>
              {result.warnings.map((w, i) => <div key={i}>⚠️ {w}</div>)}
            </div>
          )}
          {result.matches.length > 0 ? (
            <div style={{ overflowX: 'auto' }}>
              <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.85rem' }}>
                <thead>
                  <tr style={{ borderBottom: '2px solid var(--border)', textAlign: 'left' }}>
                    <th style={{ padding: '8px 10px' }}>#</th>
                    <th style={{ padding: '8px 10px' }}>티커</th>
                    <th style={{ padding: '8px 10px' }}>회사명</th>
                    <th style={{ padding: '8px 10px' }}>거래소</th>
                    <th style={{ padding: '8px 10px' }}>섹터</th>
                    <th style={{ padding: '8px 10px', textAlign: 'right' }}>시가총액</th>
                    <th style={{ padding: '8px 10px', textAlign: 'right' }}>최근 종가</th>
                    <th style={{ padding: '8px 10px', textAlign: 'right' }}>전일 대비</th>
                    <th style={{ padding: '8px 10px' }}>기준일</th>
                  </tr>
                </thead>
                <tbody>
                  {result.matches.map((m, i) => (
                    <tr key={m.ticker} style={{ borderBottom: '1px solid var(--border)' }}>
                      <td style={{ padding: '8px 10px', color: 'var(--text-muted)' }}>{i + 1}</td>
                      <td style={{ padding: '8px 10px', fontFamily: 'var(--font-mono)', fontWeight: 600 }}>{m.ticker}</td>
                      <td style={{ padding: '8px 10px', maxWidth: 200, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }} title={m.companyName}>{m.companyName}</td>
                      <td style={{ padding: '8px 10px' }}>
                        <span style={{ fontSize: '0.72rem', padding: '2px 8px', borderRadius: 999, background: 'var(--surface-hover)', border: '1px solid var(--border)' }}>{m.exchange}</span>
                      </td>
                      <td style={{ padding: '8px 10px', color: 'var(--text-muted)' }}>{m.sector}</td>
                      <td style={{ padding: '8px 10px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{fmtMarketCap(m.marketCap)}</td>
                      <td style={{ padding: '8px 10px', textAlign: 'right', fontFamily: 'var(--font-mono)' }}>{m.lastClose.toLocaleString('en-US', { maximumFractionDigits: 2 })}</td>
                      <td style={{ padding: '8px 10px', textAlign: 'right', fontFamily: 'var(--font-mono)', color: m.changePct >= 0 ? 'var(--success)' : 'var(--error)' }}>
                        {m.changePct >= 0 ? '+' : ''}{m.changePct.toFixed(2)}%
                      </td>
                      <td style={{ padding: '8px 10px', color: 'var(--text-muted)' }}>{m.lastDate}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              <p style={{ marginTop: 10, fontSize: '0.72rem', color: 'var(--text-muted)' }}>
                ※ 매수 신호는 시그널의 매수 규칙을 각 종목의 최신 봉에 적용해 판정합니다. 데이터 갱신 시점에 따라 "기준일"이 직전 영업일일 수 있습니다. 투자 판단의 참고용입니다.
              </p>
            </div>
          ) : (
            <div style={{ padding: 20, textAlign: 'center', color: 'var(--text-muted)', fontSize: '0.85rem' }}>
              조건에 맞는 매수 신호 종목이 없습니다.
            </div>
          )}
        </div>
      )}
    </div>
  );
}

function CheckLabel({ checked, onChange, label, disabled, strong }: {
  checked: boolean; onChange: (c: boolean) => void; label: string; disabled?: boolean; strong?: boolean;
}) {
  return (
    <label style={{ display: 'inline-flex', alignItems: 'center', gap: 6, cursor: disabled ? 'not-allowed' : 'pointer', opacity: disabled ? 0.5 : 1, fontSize: '0.9rem', fontWeight: strong ? 600 : 400 }}>
      <input type="checkbox" checked={checked} disabled={disabled} onChange={(e) => onChange(e.target.checked)} style={{ margin: 0 }} />
      {label}
    </label>
  );
}
