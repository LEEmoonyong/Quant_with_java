import { useCallback, useEffect, useState } from 'react';
import { api } from '../api';
import type { ExecutorHealth } from '../types';
import { AccountPanel, GatePanel, OrderPanel, OrdersPanel } from '../components/execution/AccountPanels';
import { CatalogPanel, DataPanel, PresetPanel } from '../components/execution/DataPanel';
import { GroupForm } from '../components/execution/GroupForm';
import { GroupPanel } from '../components/execution/GroupPanel';
import { Btn, Card, Pill, Sub } from '../components/execution/Ui';

/**
 * 실매매 — 파이썬 집행기의 콘솔을 자바 화면에 옮긴 것.
 *
 * <h3>여기가 실제로 하는 일</h3>
 *
 * 브라우저 → 자바 → 집행기(파이썬). <b>주문 경로는 여전히 집행기 하나</b>이고 게이트 8개·
 * 킬스위치·리스크 한도도 전부 저쪽 서버에서 걸린다. 이 화면은 그 앞단일 뿐 게이트를
 * 갖고 있지 않다.
 *
 * <h3>집행기 대시보드를 끄면 안 된다</h3>
 *
 * 죽은 세션을 되살리는 감시자가 저쪽 프로세스 안에 있다. 이 화면은 <b>대체가 아니라
 * 미러링</b>이다.
 */

type Env = 'paper' | 'live';
type Tab = 'console' | 'groups' | 'data';

export function TradingPage() {
  const [env, setEnv] = useState<Env>('paper');
  const [tab, setTab] = useState<Tab>('console');
  const [health, setHealth] = useState<ExecutorHealth | null>(null);
  const [refreshKey, setRefreshKey] = useState(0);
  const [editing, setEditing] = useState<Record<string, unknown> | null>(null);

  const bump = useCallback(() => setRefreshKey((k) => k + 1), []);

  const loadHealth = useCallback(() => {
    api.getExecutorHealth().then(setHealth).catch(() => setHealth(null));
  }, []);

  useEffect(() => {
    loadHealth();
    const t = window.setInterval(loadHealth, 15000);
    return () => window.clearInterval(t);
  }, [loadHealth]);

  // 집행기가 알려주는 실제 환경. 탭 선택과 다르면 화면이 그 사실을 말해야 한다.
  const actualEnv = health?.status?.gates.kis_env;
  const isLive = health?.status?.gates.is_live === true;

  if (health && !health.reachable) {
    return (
      <Card title="집행기에 닿지 못했다" danger>
        <Sub>{health.message}</Sub>
        <Sub>
          주소: <code>{health.url}</code> — 켜려면 파이썬 쪽에서{' '}
          <code>uv run python -m qus.cli web</code>
        </Sub>
        <Btn tone="plain" onClick={loadHealth}>다시 확인</Btn>
      </Card>
    );
  }

  return (
    <div className="flex flex-col gap-3">
      {/* ── 환경 전환 + 상태 ─────────────────────────────── */}
      <Card>
        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'center' }}>
          {(['paper', 'live'] as Env[]).map((e) => (
            <button
              key={e}
              type="button"
              onClick={() => setEnv(e)}
              style={{
                padding: '7px 20px',
                borderRadius: 10,
                fontWeight: 700,
                fontSize: '0.9rem',
                background: env === e ? (e === 'live' ? 'var(--error)' : 'var(--accent)') : 'var(--surface-hover)',
                color: env === e ? 'white' : 'var(--text-muted)',
              }}
            >
              {e === 'live' ? '실전투자' : '모의투자'}
            </button>
          ))}

          <div style={{ flex: 1 }} />

          {health?.status && (
            <>
              <Pill tone={isLive ? 'bad' : 'ok'}>집행기 {actualEnv}</Pill>
              <Pill tone={health.status.running ? 'ok' : 'muted'}>
                {health.status.running ? `세션 실행 중 (${health.status.group ?? '?'})` : '세션 없음'}
              </Pill>
              <Pill tone={(health.status.restarts ?? 0) > 0 ? 'warn' : 'muted'}>
                재시작 {health.status.restarts ?? 0}회
              </Pill>
            </>
          )}
        </div>

        {actualEnv && actualEnv !== env && (
          <Sub>
            ★ 지금 <b>{env === 'live' ? '실전투자' : '모의투자'}</b> 탭을 보고 있지만 집행기는{' '}
            <b>{actualEnv}</b> 로 떠 있다. 계좌·주문은 집행기 설정을 따르므로, 환경을 바꾸려면
            집행기 <code>.env</code> 의 <code>KIS_ENV</code> 를 고치고 다시 띄워야 한다.
          </Sub>
        )}
      </Card>

      {/* ── 탭 ───────────────────────────────────────────── */}
      <div style={{ display: 'flex', gap: 8 }}>
        {(
          [
            ['console', '계좌 · 주문'],
            ['groups', '자동매매 그룹'],
            ['data', '데이터 · 거래소'],
          ] as Array<[Tab, string]>
        ).map(([id, label]) => (
          <button
            key={id}
            type="button"
            onClick={() => setTab(id)}
            style={{
              padding: '6px 16px',
              borderRadius: 8,
              fontSize: '0.88rem',
              fontWeight: 600,
              background: tab === id ? 'var(--surface-hover)' : 'transparent',
              border: `1px solid ${tab === id ? 'var(--accent)' : 'var(--border)'}`,
              color: tab === id ? 'inherit' : 'var(--text-muted)',
            }}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === 'console' && (
        <>
          <GatePanel gates={health?.status?.gates ?? null} onRefresh={loadHealth} />
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: 12 }}>
            <AccountPanel env={env} />
            <OrderPanel env={env} onDone={bump} />
          </div>
          <OrdersPanel refreshKey={refreshKey} />
        </>
      )}

      {tab === 'groups' && (
        <>
          <GroupPanel env={env} refreshKey={refreshKey} onChanged={bump} onEdit={setEditing} />
          <GroupForm
            env={env}
            editing={editing}
            onSaved={() => {
              setEditing(null);
              bump();
            }}
            onCancel={() => setEditing(null)}
          />
          <PresetPanel refreshKey={refreshKey} />
        </>
      )}

      {tab === 'data' && (
        <>
          <DataPanel />
          <CatalogPanel />
        </>
      )}
    </div>
  );
}
