import { useCallback, useEffect, useState } from 'react';
import { api } from '../../api';
import { Btn, Card, ErrorBox, Pill, Sub, Table, show } from './Ui';

/**
 * 자동매매 그룹 — 목록 · 게이트 확인 · 세션 시작/중지.
 *
 * ★ 시작 버튼이 게이트를 여는 것이 아니다. 집행기 서버의 `groups.check_runnable` 이
 * 게이트 8개를 강제하고, 통과하지 못하면 프로세스를 만들지 않는다. 이 화면은 그 결과를
 * 보여줄 뿐이다.
 */

type Env = 'paper' | 'live';

interface SessionInfo {
  running: boolean;
  crashed: boolean;
  kill_switch_present?: boolean;
  session: {
    group?: string;
    pid?: number;
    started_at?: string;
    env?: string;
    restarts?: number;
    give_up_reason?: string;
  } | null;
}

export function GroupPanel({
  env,
  refreshKey,
  onChanged,
  onEdit,
}: {
  env: Env;
  refreshKey: number;
  onChanged: () => void;
  onEdit: (group: Record<string, unknown>) => void;
}) {
  const [groups, setGroups] = useState<Record<string, unknown>[]>([]);
  const [session, setSession] = useState<SessionInfo | null>(null);
  const [check, setCheck] = useState<{ name: string; body: unknown } | null>(null);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    try {
      const [g, s] = await Promise.all([
        api.executorRead<Record<string, unknown>[] | { groups?: Record<string, unknown>[] }>('groups'),
        api.executorRead<SessionInfo>('session'),
      ]);
      setGroups(Array.isArray(g) ? g : (g.groups ?? []));
      setSession(s);
      setError('');
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  }, []);

  useEffect(() => {
    load();
  }, [load, refreshKey]);

  async function act(kind: string, name: string) {
    setBusy(kind + name);
    setError('');
    setCheck(null);
    try {
      const out = await api.executorWrite(`groups/${kind}`, { name });
      if (kind === 'check') setCheck({ name, body: out });
      await load();
      onChanged();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy('');
    }
  }

  const info = session?.session ?? null;
  const restarts = Number(info?.restarts ?? 0);

  return (
    <Card
      title="자동매매 그룹"
      sub={
        <>
          저장된 전략 + 티커 + 매매 기간을 묶어 장중에 자동으로 매매한다.{' '}
          <b>한 번에 하나만</b> 돈다 (한 계좌 = 한 세션).
        </>
      }
      right={<Btn tone="plain" onClick={load}>새로고침</Btn>}
    >
      <ErrorBox>{error}</ErrorBox>

      {/* ── 세션 상태 ─────────────────────────────────────────── */}
      <div
        style={{
          border: '1px solid var(--border)',
          borderRadius: 8,
          padding: 10,
          display: 'flex',
          gap: 14,
          flexWrap: 'wrap',
          alignItems: 'center',
        }}
      >
        {session?.running ? (
          <>
            <Pill tone="ok">실행 중</Pill>
            <span style={{ fontWeight: 700 }}>{show(info?.group)}</span>
            <Sub>
              PID {show(info?.pid)} · {show(info?.env)} · 시작 {show(info?.started_at)}
            </Sub>
          </>
        ) : session?.crashed ? (
          <Pill tone="bad">죽었다 — 되살리기 대기</Pill>
        ) : (
          <Pill tone="muted">돌고 있는 세션 없음</Pill>
        )}

        {/* ★ 재시작 횟수는 반드시 보여야 한다. 조용히 되살아나면 "4주간 크래시 0회"를
            확인할 수 없다. */}
        <Pill tone={restarts > 0 ? 'warn' : 'muted'}>재시작 {restarts}회</Pill>
        {session?.kill_switch_present && <Pill tone="bad">킬스위치</Pill>}
        {info?.give_up_reason && <Sub>되살리기 중단: {info.give_up_reason}</Sub>}

        {(session?.running || session?.crashed) && (
          <Btn tone="danger" onClick={() => act('stop', String(info?.group ?? ''))} disabled={busy !== ''}>
            {busy.startsWith('stop') ? '중지 중…' : '세션 중지'}
          </Btn>
        )}
      </div>

      <Sub>
        되살리기는 <b>집행기 대시보드가 떠 있는 동안만</b> 동작한다 — 이 화면이 아니라 저쪽
        프로세스의 일이다.
      </Sub>

      {/* ── 그룹 목록 ─────────────────────────────────────────── */}
      <Table
        rows={groups}
        empty="그룹이 없다. 아래에서 만들 수 있다."
        columns={[
          { key: 'name', label: 'ID' },
          { key: 'label', label: '이름' },
          { key: 'env', label: '환경' },
          { key: 'cash', label: '자본', align: 'right' },
          {
            key: 'symbols',
            label: '티커',
            render: (r) => show(r.symbols ?? (r.tickers as unknown[])?.length),
          },
          {
            key: 'actions',
            label: '',
            render: (r) => {
              const name = String(r.name ?? '');
              const isRunning = session?.running && info?.group === name;
              const wrongEnv = String(r.env ?? '') !== env;
              return (
                <span style={{ display: 'inline-flex', gap: 6 }}>
                  <Btn tone="plain" onClick={() => onEdit(r)}>수정</Btn>
                  <Btn tone="plain" onClick={() => act('check', name)} disabled={busy !== ''}>
                    게이트 확인
                  </Btn>
                  <Btn
                    onClick={() => act('start', name)}
                    disabled={busy !== '' || session?.running || wrongEnv}
                    title={
                      wrongEnv
                        ? `이 그룹은 ${show(r.env)} 용이다 — 지금 탭은 ${env}`
                        : session?.running
                          ? '이미 세션이 돌고 있다 (한 계좌 = 한 세션)'
                          : ''
                    }
                  >
                    {isRunning ? '실행 중' : busy === 'start' + name ? '시작 중…' : '시작'}
                  </Btn>
                </span>
              );
            },
          },
        ]}
      />

      {check && (
        <>
          <Sub>
            <b>{check.name}</b> 게이트 확인 결과 — 통과해도 <b>세션이 시작되지는 않는다</b>.
          </Sub>
          <pre
            style={{
              background: 'var(--surface-hover)',
              border: '1px solid var(--border)',
              borderRadius: 8,
              padding: 10,
              fontSize: '0.78rem',
              overflowX: 'auto',
              margin: 0,
            }}
          >
            {JSON.stringify(check.body, null, 2)}
          </pre>
        </>
      )}
    </Card>
  );
}
