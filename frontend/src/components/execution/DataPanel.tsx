import { useCallback, useEffect, useState } from 'react';
import { api } from '../../api';
import { Btn, Card, ErrorBox, Field, Sub, Table, inputStyle, num, rowStyle, show } from './Ui';

/**
 * 데이터 · 거래소 · 전략 프리셋 — 집행기 전용 설정들.
 *
 * 자바에도 시세와 전략이 있지만 <b>이것들은 집행기의 것</b>이다. 집행기는 저장된 봉으로만
 * 매매하고, 매핑에 없는 심볼은 주문이 거부된다. 그래서 자바 쪽 데이터와 겹치지 않는다.
 */

const TFS = ['1m', '3m', '5m', '15m', '1h', '1d', '1w'];

export function DataPanel() {
  const [rows, setRows] = useState<Record<string, unknown>[]>([]);
  const [form, setForm] = useState({ symbol: '', tf: '1d', from: '' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState('');

  const load = useCallback(() => {
    api
      .executorRead<Record<string, unknown>[]>('data')
      .then((d) => setRows(Array.isArray(d) ? d : []))
      .catch((e) => setError(e instanceof Error ? e.message : String(e)));
  }, []);

  useEffect(load, [load]);

  async function sync() {
    setBusy(true);
    setError('');
    setResult('');
    try {
      const out = await api.executorWrite<Record<string, unknown>>(
        'data/sync',
        {
          symbol: form.symbol.trim().toUpperCase(),
          tf: form.tf,
          ...(form.from ? { from: form.from } : {}),
        }
      );
      setResult(`${show(out.stored)}봉 저장됨`);
      load();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card
      title="데이터"
      sub="집행기는 저장된 봉으로만 차트를 그리고 지표를 계산한다. 없으면 여기서 먼저 받는다."
      right={<Btn tone="plain" onClick={load}>새로고침</Btn>}
    >
      <div style={rowStyle}>
        <Field label="종목" width={110}>
          <input style={inputStyle} value={form.symbol} onChange={(e) => setForm({ ...form, symbol: e.target.value.toUpperCase() })} placeholder="AAPL" />
        </Field>
        <Field label="TF" width={90}>
          <select style={inputStyle} value={form.tf} onChange={(e) => setForm({ ...form, tf: e.target.value })}>
            {TFS.map((t) => (
              <option key={t} value={t}>{t}</option>
            ))}
          </select>
        </Field>
        <Field label="시작일" width={150} hint="비우면 벤더 기본">
          <input type="date" style={inputStyle} value={form.from} onChange={(e) => setForm({ ...form, from: e.target.value })} />
        </Field>
        <Btn onClick={sync} disabled={busy || !form.symbol.trim()}>
          {busy ? '받는 중…' : '봉 받기'}
        </Btn>
        {result && <Sub>{result}</Sub>}
      </div>
      <ErrorBox>{error}</ErrorBox>

      <Table
        rows={rows}
        empty="저장된 봉이 없다."
        columns={[
          { key: 'symbol', label: '종목' },
          { key: 'timeframe', label: 'TF' },
          { key: 'years', label: '연도', render: (r) => show(r.years) },
          { key: 'files', label: '파일', align: 'right' },
          { key: 'bytes', label: '크기', align: 'right', render: (r) => `${num(Number(r.bytes) / 1024, 0)} KB` },
        ]}
      />
    </Card>
  );
}

// ---------------------------------------------------------------- 거래소·심볼

export function CatalogPanel() {
  const [exchanges, setExchanges] = useState<{ total?: number; by_exchange?: Record<string, string[]>; error?: string } | null>(null);
  const [term, setTerm] = useState('');
  const [found, setFound] = useState<Record<string, unknown>[]>([]);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');

  const load = useCallback(() => {
    api
      .executorRead<{ total?: number; by_exchange?: Record<string, string[]>; error?: string }>('exchanges')
      .then(setExchanges)
      .catch((e) => setError(e instanceof Error ? e.message : String(e)));
  }, []);

  useEffect(load, [load]);

  async function search() {
    setBusy('search');
    setError('');
    try {
      const out = await api.executorRead<Record<string, unknown>[]>(`symbols/search?q=${encodeURIComponent(term)}`);
      setFound(Array.isArray(out) ? out : []);
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy('');
    }
  }

  async function add(symbol: string) {
    setBusy('add' + symbol);
    setError('');
    try {
      await api.executorWrite('symbols/add', { symbol });
      load();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy('');
    }
  }

  return (
    <Card
      title="거래소 · 심볼"
      sub={
        <>
          <b>매핑에 없는 심볼은 주문이 거부된다</b> — 무엇을 거래할 수 있는가가 곧 이 목록이다.
          (ARCA 는 KIS 코드가 확인되지 않아 빠져 있다.)
        </>
      }
      right={<Btn tone="plain" onClick={load}>새로고침</Btn>}
    >
      <ErrorBox>{error || exchanges?.error}</ErrorBox>

      <div style={rowStyle}>
        <Field label="심볼 검색" width={180}>
          <input style={inputStyle} value={term} onChange={(e) => setTerm(e.target.value)} placeholder="apple 또는 AAPL" />
        </Field>
        <Btn tone="plain" onClick={search} disabled={busy !== '' || !term.trim()}>
          {busy === 'search' ? '찾는 중…' : '검색'}
        </Btn>
      </div>

      <Table
        rows={found}
        empty=""
        columns={[
          { key: 'symbol', label: '심볼' },
          { key: 'name', label: '이름' },
          { key: 'exchange', label: '거래소' },
          {
            key: 'add',
            label: '',
            render: (r) => (
              <Btn tone="plain" onClick={() => add(String(r.symbol ?? ''))} disabled={busy !== ''}>
                등록
              </Btn>
            ),
          },
        ]}
      />

      <Sub>등록된 심볼 {show(exchanges?.total)}개</Sub>
      {exchanges?.by_exchange &&
        Object.entries(exchanges.by_exchange).map(([ex, symbols]) => (
          <div key={ex} style={{ fontSize: '0.8rem' }}>
            <b>{ex}</b> ({symbols.length}) — {symbols.join(', ')}
          </div>
        ))}
    </Card>
  );
}

// ---------------------------------------------------------------- 프리셋

export function PresetPanel({ refreshKey }: { refreshKey: number }) {
  const [rows, setRows] = useState<Record<string, unknown>[]>([]);
  const [error, setError] = useState('');

  useEffect(() => {
    api
      .executorRead<Record<string, unknown>[] | { presets?: Record<string, unknown>[] }>('presets')
      .then((p) => setRows(Array.isArray(p) ? p : (p.presets ?? [])))
      .catch((e) => setError(e instanceof Error ? e.message : String(e)));
  }, [refreshKey]);

  return (
    <Card
      title="전략 프리셋 (집행기)"
      sub={
        <>
          그룹에 넣을 수 있는 전략들이다. <b>검증 기록이 있고 출처가 java 인 것만</b> 자동매매에
          들어간다 — <b>집행</b> 탭이나 <b>AI 데스크</b>에서 보내면 기록이 붙는다.
        </>
      }
    >
      <ErrorBox>{error}</ErrorBox>
      <Table
        rows={rows}
        empty="프리셋이 없다."
        columns={[
          { key: 'name', label: '이름' },
          { key: 'label', label: '표시명' },
          { key: 'timeframe', label: 'TF' },
          {
            key: 'validated',
            label: '검증',
            render: (r) => {
              const bt = r.backtest as Record<string, unknown> | undefined;
              if (!bt) return <span style={{ color: 'var(--text-muted)' }}>없음</span>;
              const java = bt.source === 'java';
              const matched = bt.rules_matched !== false;
              return (
                <span style={{ color: java && matched ? 'var(--success)' : 'var(--warning)' }}>
                  {java ? 'java' : String(bt.source ?? '?')}
                  {!matched && ' · 규칙 대조 안 됨'}
                </span>
              );
            },
          },
          {
            key: 'perf',
            label: '성적',
            align: 'right',
            render: (r) => {
              const bt = r.backtest as Record<string, unknown> | undefined;
              if (!bt) return '—';
              return `${show(bt.total_return_pct)}% / MDD ${num(Number(bt.max_drawdown) * 100)}%`;
            },
          },
        ]}
      />
    </Card>
  );
}
