import { useCallback, useEffect, useState } from 'react';
import { api } from '../../api';
import { Btn, Card, ErrorBox, Field, Pill, Pnl, Sub, Table, inputStyle, num, rowStyle, show } from './Ui';

/**
 * 게이트 · 계좌 · 보유종목 · 수동주문 · 미체결/체결.
 *
 * 파이썬 대시보드의 실전/모의 탭 왼쪽 절반을 그대로 옮긴 것이다. 스키마는 집행기가
 * 소유하므로 여기서는 열만 고르고 값은 그대로 보여준다.
 */

type Env = 'paper' | 'live';

// ---------------------------------------------------------------- 게이트

interface Gates {
  kis_env: string;
  live_trading_enabled: boolean;
  is_live: boolean;
  kill_switch_present: boolean;
  kill_switch_file?: string;
  paper_lock_present?: boolean;
  rate_limit_per_sec?: number;
  ws_max_subscriptions?: number;
}

export function GatePanel({ gates, onRefresh }: { gates: Gates | null; onRefresh: () => void }) {
  if (!gates) {
    return (
      <Card title="게이트">
        <Sub>집행기에서 읽는 중…</Sub>
      </Card>
    );
  }
  const live = gates.is_live;
  return (
    <Card
      title="안전 게이트"
      danger={live}
      right={<Btn tone="plain" onClick={onRefresh}>새로고침</Btn>}
      sub={
        live
          ? '★ 실계좌 모드다. KIS_ENV=live 와 LIVE_TRADING_ENABLED=true 가 둘 다 켜져 있다.'
          : '둘 다 참이어야 실전이다. 지금은 실계좌 주문이 나갈 수 없다.'
      }
    >
      <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
        <Pill tone={live ? 'bad' : 'ok'}>KIS_ENV = {gates.kis_env}</Pill>
        <Pill tone={gates.live_trading_enabled ? 'warn' : 'ok'}>
          LIVE_TRADING_ENABLED = {gates.live_trading_enabled ? 'true' : 'false'}
        </Pill>
        <Pill tone={live ? 'bad' : 'ok'}>{live ? '★ 실계좌' : '모의계좌'}</Pill>
        {gates.kill_switch_present && <Pill tone="bad">킬스위치 켜짐 — 신규 진입 중단</Pill>}
        {gates.paper_lock_present && <Pill tone="warn">세션 락 있음</Pill>}
        {gates.rate_limit_per_sec !== undefined && (
          <Pill tone="muted">유량 {gates.rate_limit_per_sec}/s</Pill>
        )}
      </div>
    </Card>
  );
}

// ---------------------------------------------------------------- 계좌

export function AccountPanel({ env }: { env: Env }) {
  const [data, setData] = useState<Record<string, unknown> | null>(null);
  const [positions, setPositions] = useState<Record<string, unknown>[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setBusy(true);
    setError('');
    try {
      // ★ 이 호출은 집행기가 KIS 를 부른다 — 느리다. 자동 새로고침을 걸지 않는 이유다.
      const res = await api.executorRead<Record<string, unknown>>(`account?env=${env}`);
      setData(res);
      const raw = (res.positions ?? res.holdings) as Record<string, unknown>[] | undefined;
      setPositions(Array.isArray(raw) ? raw : []);
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  }, [env]);

  return (
    <Card
      title="계좌"
      sub="증권사(KIS)가 알려주는 잔고다. 평가손익·수익률은 KIS 가 계산한 값을 그대로 보여준다 — 다시 계산하면 환율·수수료 처리가 달라 계좌와 어긋난다."
      right={
        <Btn tone="plain" onClick={load} disabled={busy}>
          {busy ? '조회 중…' : '조회'}
        </Btn>
      }
    >
      <ErrorBox>{error}</ErrorBox>
      {!data && !error && <Sub>조회 버튼을 누르면 KIS 에 물어본다 (몇 초 걸린다).</Sub>}
      {data && (
        <>
          <div style={{ display: 'flex', gap: 18, flexWrap: 'wrap' }}>
            {['cash', 'available_cash', 'total_eval', 'total_pnl'].map((k) =>
              data[k] === undefined ? null : (
                <div key={k}>
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>{k}</div>
                  <div style={{ fontWeight: 700, fontSize: '1.05rem' }}>
                    {k === 'total_pnl' ? <Pnl value={data[k]} /> : num(data[k])}
                  </div>
                </div>
              )
            )}
          </div>
          <h3 style={{ fontSize: '0.85rem', margin: '6px 0 0' }}>보유 종목</h3>
          <Table
            rows={positions}
            empty="보유 종목이 없다."
            columns={[
              { key: 'symbol', label: '종목' },
              { key: 'qty', label: '수량', align: 'right' },
              { key: 'avg_price', label: '평단', align: 'right', render: (r) => num(r.avg_price) },
              { key: 'price', label: '현재가', align: 'right', render: (r) => num(r.price ?? r.last) },
              {
                key: 'pnl',
                label: '평가손익',
                align: 'right',
                render: (r) => <Pnl value={r.pnl ?? r.eval_pnl} />,
              },
              {
                key: 'pnl_pct',
                label: '수익률',
                align: 'right',
                render: (r) => <Pnl value={r.pnl_pct ?? r.return_pct} suffix="%" />,
              },
            ]}
          />
        </>
      )}
    </Card>
  );
}

// ---------------------------------------------------------------- 수동 주문

export function OrderPanel({ env, onDone }: { env: Env; onDone: () => void }) {
  const [form, setForm] = useState({ symbol: '', side: 'buy', qty: '1', price: '', order_type: 'LIMIT' });
  const [preview, setPreview] = useState<unknown>(null);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const [result, setResult] = useState<unknown>(null);

  function set(k: string, v: string) {
    setForm((f) => ({ ...f, [k]: v }));
    setPreview(null);
    setResult(null);
  }

  const body = { ...form, env, qty: form.qty, price: form.price || undefined };

  async function run(kind: 'preview' | 'submit') {
    setBusy(kind);
    setError('');
    try {
      const out = await api.executorWrite(`order/${kind}`, body);
      if (kind === 'preview') setPreview(out);
      else {
        setResult(out);
        setPreview(null);
        onDone();
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy('');
    }
  }

  const live = env === 'live';
  return (
    <Card
      title="수동 주문"
      danger={live}
      sub={
        <>
          <b>미리보기</b>는 주문을 내지 않고 게이트만 확인한다. 게이트는 집행기 서버가
          강제하며 이 화면에서 끌 수 없다.
          {live && <b style={{ color: 'var(--error)' }}> ★ 실계좌 탭이다.</b>}
        </>
      }
    >
      <div style={rowStyle}>
        <Field label="종목" width={110}>
          <input style={inputStyle} value={form.symbol} onChange={(e) => set('symbol', e.target.value.toUpperCase())} placeholder="AAPL" />
        </Field>
        <Field label="방향" width={90}>
          <select style={inputStyle} value={form.side} onChange={(e) => set('side', e.target.value)}>
            <option value="buy">매수</option>
            <option value="sell">매도</option>
          </select>
        </Field>
        <Field label="수량" width={80}>
          <input style={inputStyle} value={form.qty} onChange={(e) => set('qty', e.target.value)} />
        </Field>
        <Field label="가격" width={110} hint="비우면 시장가 계열">
          <input style={inputStyle} value={form.price} onChange={(e) => set('price', e.target.value)} />
        </Field>
        <Field label="주문유형" width={150}>
          <select style={inputStyle} value={form.order_type} onChange={(e) => set('order_type', e.target.value)}>
            <option value="LIMIT">지정가</option>
            <option value="MARKETABLE_LIMIT">즉시체결형</option>
          </select>
        </Field>
      </div>

      <div style={{ display: 'flex', gap: 8 }}>
        <Btn tone="plain" onClick={() => run('preview')} disabled={busy !== '' || !form.symbol}>
          {busy === 'preview' ? '확인 중…' : '미리보기 (게이트 확인)'}
        </Btn>
        <Btn
          tone={live ? 'danger' : 'primary'}
          onClick={() => run('submit')}
          disabled={busy !== '' || !preview}
          title={preview ? '' : '먼저 미리보기로 게이트를 확인할 것'}
        >
          {busy === 'submit' ? '제출 중…' : live ? '★ 실계좌 주문 제출' : '주문 제출'}
        </Btn>
      </div>

      <ErrorBox>{error}</ErrorBox>
      {preview !== null && (
        <pre style={preStyle}>{JSON.stringify(preview, null, 2)}</pre>
      )}
      {result !== null && (
        <>
          <Sub>제출됨</Sub>
          <pre style={preStyle}>{JSON.stringify(result, null, 2)}</pre>
        </>
      )}
    </Card>
  );
}

// ---------------------------------------------------------------- 주문·체결

export function OrdersPanel({ refreshKey }: { refreshKey: number }) {
  const [orders, setOrders] = useState<{ open?: unknown[]; unknown?: unknown[] } | null>(null);
  const [fills, setFills] = useState<Record<string, unknown>[]>([]);
  const [error, setError] = useState('');

  useEffect(() => {
    Promise.all([
      api.executorRead<{ open?: unknown[]; unknown?: unknown[] }>('orders'),
      api.executorRead<Record<string, unknown>[]>('fills'),
    ])
      .then(([o, f]) => {
        setOrders(o);
        setFills(Array.isArray(f) ? f : []);
        setError('');
      })
      .catch((e) => setError(e instanceof Error ? e.message : String(e)));
  }, [refreshKey]);

  const unknownRows = (orders?.unknown ?? []) as Record<string, unknown>[];
  return (
    <Card title="주문 · 체결">
      <ErrorBox>{error}</ErrorBox>
      {unknownRows.length > 0 && (
        <div
          style={{
            border: '1px solid var(--error)',
            color: 'var(--error)',
            borderRadius: 8,
            padding: 8,
            fontSize: '0.82rem',
          }}
        >
          ★ UNKNOWN 주문이 {unknownRows.length}건 있다. <b>그 종목은 신규 주문이 막혀 있다</b> —
          체결됐는지 모르는 상태에서 또 내면 중복 주문이 된다.
        </div>
      )}
      <h3 style={{ fontSize: '0.85rem', margin: 0 }}>미체결</h3>
      <Table
        rows={(orders?.open ?? []) as Record<string, unknown>[]}
        empty="미체결 주문이 없다."
        columns={[
          { key: 'ts', label: '시각' },
          { key: 'symbol', label: '종목' },
          { key: 'side', label: '방향' },
          { key: 'qty', label: '수량', align: 'right' },
          { key: 'price', label: '가격', align: 'right', render: (r) => num(r.price) },
          { key: 'status', label: '상태' },
        ]}
      />
      {unknownRows.length > 0 && (
        <>
          <h3 style={{ fontSize: '0.85rem', margin: 0, color: 'var(--error)' }}>UNKNOWN</h3>
          <Table
            rows={unknownRows}
            columns={[
              { key: 'ts', label: '시각' },
              { key: 'symbol', label: '종목' },
              { key: 'side', label: '방향' },
              { key: 'qty', label: '수량', align: 'right' },
              { key: 'status', label: '상태' },
            ]}
          />
        </>
      )}
      <h3 style={{ fontSize: '0.85rem', margin: 0 }}>체결 기록</h3>
      <Table
        rows={fills}
        empty="체결 기록이 없다."
        columns={[
          { key: 'ts', label: '시각' },
          { key: 'symbol', label: '종목' },
          { key: 'side', label: '방향' },
          { key: 'qty', label: '수량', align: 'right' },
          { key: 'price', label: '체결가', align: 'right', render: (r) => num(r.price) },
          { key: 'fee', label: '수수료', align: 'right', render: (r) => show(r.fee) },
        ]}
      />
    </Card>
  );
}

const preStyle: React.CSSProperties = {
  background: 'var(--surface-hover)',
  border: '1px solid var(--border)',
  borderRadius: 8,
  padding: 10,
  fontSize: '0.78rem',
  overflowX: 'auto',
  margin: 0,
};
