import { useCallback, useEffect, useState } from 'react';
import { api } from '../api';
import type {
  ExecutionPushResult,
  ExecutorHealth,
  StrategyInfoDto,
} from '../types';

/**
 * 집행 페이지 — 자바에서 고른 전략을 파이썬 집행기로 넘기고, 집행 상태를 본다.
 *
 * 여기서 할 수 없는 것이 하나 있고, 그것이 중요하다: **자동매매를 시작할 수 없다.**
 * 최종 승인은 사람이 집행기 화면에서 한 번만 한다. 승인 창구가 둘이 되면 어느 쪽이
 * 눌렀는지 모르는 주문이 생긴다.
 */

/** 집행기가 아는 주기만 고르게 한다. 없는 주기를 보내면 서버가 거부한다. */
const INTERVALS = ['M1', 'M3', 'M5', 'M15', 'H1', 'D1', 'W1'];

function today(): string {
  return new Date().toISOString().slice(0, 10);
}

function yearsAgo(n: number): string {
  const d = new Date();
  d.setFullYear(d.getFullYear() - n);
  return d.toISOString().slice(0, 10);
}

export function ExecutionPage() {
  const [health, setHealth] = useState<ExecutorHealth | null>(null);
  const [strategies, setStrategies] = useState<StrategyInfoDto[]>([]);

  const [strategyId, setStrategyId] = useState('');
  const [symbol, setSymbol] = useState('');
  const [interval, setIntervalValue] = useState('D1');
  const [startDate, setStartDate] = useState(yearsAgo(3));
  const [endDate, setEndDate] = useState(today());
  const [presetName, setPresetName] = useState('');

  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState<ExecutionPushResult | null>(null);

  const loadHealth = useCallback(() => {
    api.getExecutorHealth().then(setHealth).catch(() => setHealth(null));
  }, []);

  useEffect(() => {
    loadHealth();
    api.getUserStrategies().then(setStrategies).catch(() => setStrategies([]));
    // 15초마다 다시 본다. 집행기가 죽은 것을 화면이 모르고 있으면 안 된다.
    const timer = window.setInterval(loadHealth, 15000);
    return () => window.clearInterval(timer);
  }, [loadHealth]);

  async function push() {
    setBusy(true);
    setError('');
    setResult(null);
    try {
      const out = await api.pushToExecutor({
        strategyId,
        symbol,
        interval,
        startDate,
        endDate,
        presetName: presetName.trim() || undefined,
      });
      setResult(out);
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  }

  const canPush = Boolean(strategyId && symbol.trim() && startDate && endDate) && !busy;

  return (
    <div className="flex flex-col gap-3">
      <ExecutorStatus health={health} onRefresh={loadHealth} />

      <section style={card}>
        <h2 style={h2}>전략을 집행기로 보내기</h2>
        <p style={sub}>
          전략을 <b>서버에서 다시 백테스트해서</b> 그 결과와 함께 보낸다. 화면이 들고 있는
          숫자를 쓰지 않으므로, 집행기에 남는 성적은 반드시 이 엔진이 계산한 값이다.
          주문은 나가지 않는다.
        </p>

        <div style={grid}>
          <label style={label}>
            전략
            <select
              value={strategyId}
              onChange={(e) => setStrategyId(e.target.value)}
              style={input}
            >
              <option value="">— 고르기 —</option>
              {strategies.map((s) => (
                <option key={s.id} value={s.id}>{s.name}</option>
              ))}
            </select>
          </label>

          <label style={label}>
            종목
            <input
              value={symbol}
              onChange={(e) => setSymbol(e.target.value)}
              placeholder="AAPL"
              style={input}
            />
          </label>

          <label style={label}>
            주기
            <select
              value={interval}
              onChange={(e) => setIntervalValue(e.target.value)}
              style={input}
            >
              {INTERVALS.map((tf) => (
                <option key={tf} value={tf}>{tf}</option>
              ))}
            </select>
          </label>

          <label style={label}>
            시작
            <input type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} style={input} />
          </label>

          <label style={label}>
            종료
            <input type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} style={input} />
          </label>

          <label style={label}>
            프리셋 이름 (비우면 전략 이름)
            <input
              value={presetName}
              onChange={(e) => setPresetName(e.target.value)}
              placeholder="자동"
              style={input}
            />
          </label>
        </div>

        <p style={sub}>
          주기 목록이 자바 백테스트 화면보다 짧다. 집행기에 없는 주기(M10·M30·H4·MN1·Y1)로
          검증한 전략을 가장 가까운 주기로 바꿔 보내면 <b>검증한 것과 다른 것을 실행하게
          되므로</b> 그렇게 하지 않는다.
        </p>

        <button type="button" onClick={push} disabled={!canPush} style={primaryButton(canPush)}>
          {busy ? '백테스트 후 전송 중…' : '백테스트하고 집행기로 보내기'}
        </button>

        {error && <div style={errorBox}>{error}</div>}
        {result && <PushResultView result={result} />}
      </section>
    </div>
  );
}

// ---------------------------------------------------------------- 상태

function ExecutorStatus({ health, onRefresh }: { health: ExecutorHealth | null; onRefresh: () => void }) {
  if (!health) {
    return <section style={card}><h2 style={h2}>집행기</h2><p style={sub}>확인 중…</p></section>;
  }

  if (!health.enabled) {
    return (
      <section style={card}>
        <h2 style={h2}>집행기</h2>
        <p style={sub}>연동이 꺼져 있다 (<code>qus.executor.enabled=false</code>).</p>
      </section>
    );
  }

  if (!health.reachable) {
    return (
      <section style={{ ...card, borderColor: 'var(--danger, #dc2626)' }}>
        <h2 style={h2}>집행기에 닿지 못했다</h2>
        <p style={sub}>{health.message}</p>
        <p style={sub}>
          주소: <code>{health.url}</code> — 집행기를 켜려면 파이썬 쪽에서
          <code> uv run python -m qus.cli web</code>
        </p>
        <button type="button" onClick={onRefresh} style={miniButton}>다시 확인</button>
      </section>
    );
  }

  const s = health.status;
  const live = s?.gates.is_live === true;

  return (
    <section style={card}>
      <h2 style={h2}>
        집행기 <span style={{ color: 'var(--success, #16a34a)', fontSize: '0.85rem' }}>● 살아 있음</span>
      </h2>
      <div style={{ display: 'flex', gap: 18, flexWrap: 'wrap', alignItems: 'center' }}>
        <Stat label="환경" value={s?.gates.kis_env ?? '?'} emphasis={live} />
        <Stat label="실계좌 게이트" value={live ? '★ 열림 (실전)' : '닫힘 (모의)'} emphasis={live} />
        <Stat label="세션" value={s?.running ? `실행 중 (${s.group ?? '?'})` : s?.crashed ? '죽음' : '없음'} />
        {/* ★ 재시작 횟수는 반드시 보여야 한다. 조용히 되살아나면 무중단 운영을 확인할 수 없다. */}
        <Stat label="재시작" value={String(s?.restarts ?? 0)} emphasis={(s?.restarts ?? 0) > 0} />
        {s?.gates.kill_switch_present && <Stat label="킬스위치" value="켜짐" emphasis />}
      </div>
      {s?.give_up_reason && <p style={sub}>되살리기 중단: {s.give_up_reason}</p>}
      <p style={sub}>
        자동매매 시작·중지는 <b>여기서 하지 않는다.</b> 집행기 화면(<code>{health.url}</code>)에서
        사람이 한 번만 승인한다.
      </p>
    </section>
  );
}

function Stat({ label, value, emphasis }: { label: string; value: string; emphasis?: boolean }) {
  return (
    <div>
      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>{label}</div>
      <div style={{ fontWeight: 700, color: emphasis ? 'var(--danger, #dc2626)' : 'inherit' }}>{value}</div>
    </div>
  );
}

// ---------------------------------------------------------------- 결과

function PushResultView({ result }: { result: ExecutionPushResult }) {
  const matched = result.executor.rules_matched;
  const m = result.metrics;

  return (
    <div style={{ ...card, marginTop: 12, background: 'var(--surface-hover)' }}>
      <h3 style={{ ...h2, fontSize: '1rem' }}>전송됨 — 프리셋 <code>{result.preset}</code></h3>

      <div style={{ display: 'flex', gap: 18, flexWrap: 'wrap' }}>
        <Stat label="수익률" value={`${m.totalReturnPct.toFixed(2)}%`} />
        <Stat label="최대낙폭" value={`${m.maxDrawdownPct.toFixed(2)}%`} />
        <Stat label="승률" value={`${m.winRatePct.toFixed(1)}%`} />
        <Stat label="봉/체결" value={`${m.bars} / ${m.fills}`} />
      </div>

      <p style={sub}>
        {result.executor.created
          ? '집행기에 없던 전략이라 규칙 JSON 으로 새로 만들었다.'
          : '집행기에 이미 있던 전략이다.'}{' '}
        {matched === false && (
          <b style={{ color: 'var(--danger, #dc2626)' }}>
            규칙 대조 안 됨 — 저쪽 전략이 이 전략과 같은지 아무도 확인하지 않았다.
          </b>
        )}
        {matched === true && '규칙이 대조됐다.'}
      </p>

      {result.protectiveExits.length > 0 && (
        <div>
          <h4 style={{ ...h2, fontSize: '0.9rem' }}>★ 아직 손으로 옮겨야 하는 것</h4>
          <p style={sub}>
            손절·익절·트레일링은 집행기에서 규칙이 아니라 <b>티커 설정</b>이라 이 경로로
            넘어가지 않는다. 집행기 그룹 화면에서 아래 값을 넣을 것.
          </p>
          <table style={{ width: '100%', fontSize: '0.85rem' }}>
            <thead>
              <tr><th style={th}>자바 규칙</th><th style={th}>집행기 설정</th><th style={th}>값</th><th style={th}>비고</th></tr>
            </thead>
            <tbody>
              {result.protectiveExits.map((p) => (
                <tr key={p.javaRule + p.pythonSetting}>
                  <td style={td}>{p.javaRule}</td>
                  <td style={td}><code>{p.pythonSetting}</code></td>
                  <td style={td}>{p.value}</td>
                  <td style={td}>{p.note ?? ''}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {result.notes.length > 0 && (
        <ul style={{ ...sub, paddingLeft: 18 }}>
          {result.notes.map((n) => <li key={n}>{n}</li>)}
        </ul>
      )}
    </div>
  );
}

// ---------------------------------------------------------------- 스타일

const card: React.CSSProperties = {
  border: '1px solid var(--border)',
  borderRadius: 12,
  padding: 16,
  background: 'var(--surface)',
  display: 'flex',
  flexDirection: 'column',
  gap: 10,
};

const h2: React.CSSProperties = { fontSize: '1.1rem', fontWeight: 700, margin: 0 };
const sub: React.CSSProperties = { fontSize: '0.85rem', color: 'var(--text-muted)', margin: 0 };
const grid: React.CSSProperties = {
  display: 'grid',
  gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
  gap: 12,
};
const label: React.CSSProperties = { display: 'flex', flexDirection: 'column', gap: 4, fontSize: '0.85rem' };
const input: React.CSSProperties = {
  padding: '8px 10px',
  borderRadius: 8,
  border: '1px solid var(--border)',
  background: 'var(--surface-hover)',
  color: 'inherit',
};
const th: React.CSSProperties = { textAlign: 'left', padding: '4px 6px', color: 'var(--text-muted)' };
const td: React.CSSProperties = { padding: '4px 6px', borderTop: '1px solid var(--border)' };
const miniButton: React.CSSProperties = {
  padding: '6px 14px', borderRadius: 8, background: 'var(--surface-hover)', alignSelf: 'flex-start',
};
const errorBox: React.CSSProperties = {
  padding: 12,
  borderRadius: 8,
  border: '1px solid var(--danger, #dc2626)',
  color: 'var(--danger, #dc2626)',
  fontSize: '0.85rem',
  whiteSpace: 'pre-wrap',
};

function primaryButton(enabled: boolean): React.CSSProperties {
  return {
    padding: '10px 24px',
    borderRadius: 10,
    fontWeight: 600,
    alignSelf: 'flex-start',
    background: enabled ? 'var(--accent)' : 'var(--surface-hover)',
    color: enabled ? 'white' : 'var(--text-muted)',
    cursor: enabled ? 'pointer' : 'not-allowed',
  };
}
