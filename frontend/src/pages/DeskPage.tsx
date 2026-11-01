import { useCallback, useEffect, useState } from 'react';
import { api } from '../api';
import type { DeskActor, DeskMemo, DeskStatus, IdeaStage, InvestmentIdea } from '../types';

/**
 * AI 데스크 — 리서치·리스크·PM 이 검토하고, CIO(사람)가 결정한다.
 *
 * 이 화면의 규칙 하나: **결론만 보여주지 않는다.** 각 팀의 주장 전문과 스스로 밝힌 약점을
 * 펼쳐 두고, 그걸 읽은 뒤에 승인 버튼을 누르게 한다. 요약만 보고 결재하면 단계가 넷이어도
 * 실제로 검토한 사람은 없는 것이 된다.
 */

const STAGE_LABEL: Record<IdeaStage, string> = {
  DRAFT: '리서치 제안',
  RISK_REVIEWED: '리스크 통과',
  PM_APPROVED: 'PM 통과 — CIO 결재 대기',
  CIO_APPROVED: '★ 승인됨 — 전송 대기',
  LIVE: '집행기로 전송됨',
  REJECTED: '기각',
};

const ACTOR_LABEL: Record<DeskActor, string> = {
  RESEARCH: '리서치',
  RISK: '리스크',
  PM: '포트폴리오 매니저',
  CIO: 'CIO (나)',
};

export function DeskPage() {
  const [status, setStatus] = useState<DeskStatus | null>(null);
  const [ideas, setIdeas] = useState<InvestmentIdea[]>([]);
  const [selected, setSelected] = useState<string | null>(null);
  const [brief, setBrief] = useState('');
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');

  const reload = useCallback(async () => {
    try {
      setIdeas(await api.getIdeas());
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  }, []);

  useEffect(() => {
    api.getDeskStatus().then(setStatus).catch(() => setStatus(null));
    reload();
  }, [reload]);

  async function act(label: string, fn: () => Promise<InvestmentIdea>) {
    setBusy(label);
    setError('');
    try {
      const idea = await fn();
      setSelected(idea.id);
      await reload();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy('');
    }
  }

  const current = ideas.find((i) => i.id === selected) ?? null;

  return (
    <div className="flex flex-col gap-3">
      <DeskStatusBar status={status} />

      <section style={card}>
        <h2 style={h2}>리서치에 아이디어를 요청한다</h2>
        <p style={sub}>
          방향을 주면 그 안에서, 비워 두면 알아서 고른다. 리서치는 <b>실행할 수 있는 계획</b>을
          만든다 — 진입·청산 규칙, 비중, 기간, 손절까지. 집행하는 쪽이 판단할 것을 남기지 않는다.
        </p>
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          <input
            value={brief}
            onChange={(e) => setBrief(e.target.value)}
            placeholder="예: 반도체 모멘텀 / AAPL 을 봐 줘 / 방어적인 아이디어"
            style={{ ...input, flex: 1, minWidth: 260 }}
          />
          <button
            type="button"
            disabled={!status?.usable || busy !== ''}
            onClick={() => act('research', () => api.researchIdea(brief))}
            style={button(Boolean(status?.usable) && busy === '')}
          >
            {busy === 'research' ? '생각하는 중…' : '아이디어 만들기'}
          </button>
        </div>
      </section>

      {error && <div style={errorBox}>{error}</div>}

      <div style={{ display: 'grid', gridTemplateColumns: 'minmax(260px, 1fr) 2.2fr', gap: 12 }}>
        <IdeaList ideas={ideas} selected={selected} onSelect={setSelected} />
        {current ? (
          <IdeaDetail idea={current} busy={busy} onAct={act} />
        ) : (
          <section style={card}>
            <p style={sub}>왼쪽에서 아이디어를 고르면 각 팀이 뭐라고 했는지 볼 수 있다.</p>
          </section>
        )}
      </div>
    </div>
  );
}

// ---------------------------------------------------------------- 상태

function DeskStatusBar({ status }: { status: DeskStatus | null }) {
  if (!status) return null;
  if (status.usable) {
    return (
      <section style={{ ...card, padding: 12 }}>
        <div style={sub}>
          데스크 준비됨 · 모델 <code>{status.model}</code> · 결재선{' '}
          <b>리서치 → 리스크 → PM → ★CIO(나) → 집행기</b>
        </div>
      </section>
    );
  }
  return (
    <section style={{ ...card, borderColor: 'var(--danger, #dc2626)' }}>
      <h2 style={h2}>데스크를 쓸 수 없다</h2>
      <p style={sub}>{status.message}</p>
      <p style={sub}>
        키를 넣는 법: <code>$env:ANTHROPIC_API_KEY = "sk-ant-..."</code> 후 앱 재시작.
        키가 없어도 백테스트 기능은 그대로 쓸 수 있다.
      </p>
    </section>
  );
}

// ---------------------------------------------------------------- 목록

function IdeaList({
  ideas,
  selected,
  onSelect,
}: {
  ideas: InvestmentIdea[];
  selected: string | null;
  onSelect: (id: string) => void;
}) {
  return (
    <section style={{ ...card, gap: 6 }}>
      <h2 style={h2}>아이디어 ({ideas.length})</h2>
      {ideas.length === 0 && <p style={sub}>아직 없다.</p>}
      {ideas.map((idea) => (
        <button
          key={idea.id}
          type="button"
          onClick={() => onSelect(idea.id)}
          style={{
            textAlign: 'left',
            padding: 10,
            borderRadius: 8,
            border: '1px solid var(--border)',
            background: selected === idea.id ? 'var(--surface-hover)' : 'transparent',
          }}
        >
          <div style={{ fontWeight: 700 }}>
            {idea.symbol} · {idea.title}
          </div>
          <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
            <StageBadge stage={idea.stage} /> · 비중 {idea.targetWeightPct}% · 손절 {idea.stopLossPct}%
          </div>
        </button>
      ))}
    </section>
  );
}

function StageBadge({ stage }: { stage: IdeaStage }) {
  const danger = stage === 'REJECTED';
  const strong = stage === 'CIO_APPROVED' || stage === 'LIVE';
  return (
    <span
      style={{
        fontWeight: 700,
        color: danger ? 'var(--danger, #dc2626)' : strong ? 'var(--success, #16a34a)' : 'inherit',
      }}
    >
      {STAGE_LABEL[stage]}
    </span>
  );
}

// ---------------------------------------------------------------- 상세

function IdeaDetail({
  idea,
  busy,
  onAct,
}: {
  idea: InvestmentIdea;
  busy: string;
  onAct: (label: string, fn: () => Promise<InvestmentIdea>) => Promise<void>;
}) {
  const [note, setNote] = useState('');
  const working = busy !== '';

  return (
    <section style={card}>
      <h2 style={h2}>
        {idea.symbol} · {idea.title}
      </h2>
      <div style={sub}>
        <StageBadge stage={idea.stage} /> · {idea.timeframe} · 목표 비중 {idea.targetWeightPct}% ·
        보유 {idea.horizonDays}일 · 손절 {idea.stopLossPct}% / 익절 {idea.takeProfitPct}%
        {idea.presetName && ` · 집행기 프리셋 ${idea.presetName}`}
      </div>

      <h3 style={h3}>논지</h3>
      <p style={{ whiteSpace: 'pre-wrap', margin: 0 }}>{idea.thesis}</p>

      <h3 style={h3}>규칙</h3>
      <div style={sub}>
        <div>
          <b>진입:</b>{' '}
          {idea.entryRules.map((r) => `${r.indicator}${paramText(r.params)}`).join(' AND ') || '(없음)'}
        </div>
        <div>
          <b>청산:</b>{' '}
          {idea.exitRules.map((r) => `${r.indicator}${paramText(r.params)}`).join(' AND ') ||
            '(손절·익절만)'}
        </div>
      </div>

      <h3 style={h3}>검토 기록</h3>
      {idea.memos.length === 0 && <p style={sub}>아직 없다.</p>}
      {idea.memos.map((memo, i) => (
        <MemoCard key={`${memo.actor}-${i}`} memo={memo} />
      ))}

      <h3 style={h3}>다음 단계</h3>
      <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
        {idea.stage === 'DRAFT' && (
          <button
            type="button"
            disabled={working}
            onClick={() => onAct('risk', () => api.reviewIdeaRisk(idea.id))}
            style={button(!working)}
          >
            {busy === 'risk' ? '리스크 검토 중…' : '리스크 팀에 넘기기'}
          </button>
        )}
        {idea.stage === 'RISK_REVIEWED' && (
          <button
            type="button"
            disabled={working}
            onClick={() => onAct('pm', () => api.reviewIdeaPm(idea.id))}
            style={button(!working)}
          >
            {busy === 'pm' ? 'PM 검토 중…' : 'PM 에게 넘기기'}
          </button>
        )}
        {idea.stage === 'PM_APPROVED' && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8, width: '100%' }}>
            <p style={sub}>
              ★ <b>여기서부터는 내 결정이다.</b> 위 검토 기록을 읽고 판단할 것 — 각 팀이 밝힌
              약점이 감당할 만한지가 핵심이다.
            </p>
            <input
              value={note}
              onChange={(e) => setNote(e.target.value)}
              placeholder="결정 사유 (나중에 왜 그랬는지 보려면 남길 것)"
              style={input}
            />
            <div style={{ display: 'flex', gap: 8 }}>
              <button
                type="button"
                disabled={working}
                onClick={() => onAct('approve', () => api.decideIdea(idea.id, true, note))}
                style={button(!working)}
              >
                승인
              </button>
              <button
                type="button"
                disabled={working}
                onClick={() => onAct('reject', () => api.decideIdea(idea.id, false, note))}
                style={{ ...button(!working), background: 'var(--surface-hover)', color: 'inherit' }}
              >
                반려
              </button>
            </div>
          </div>
        )}
        {idea.stage === 'CIO_APPROVED' && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <p style={sub}>
              승인됐다. 집행기로 보내면 전략과 검증 기록이 등록되고 <b>자동매매 자격</b>이 생긴다 —
              주문은 나가지 않는다. 실제로 돌리는 것은 집행기 화면에서 한 번 더 누른다.
            </p>
            <button
              type="button"
              disabled={working}
              onClick={() => onAct('send', () => api.sendIdeaToExecutor(idea.id))}
              style={button(!working)}
            >
              {busy === 'send' ? '백테스트 후 전송 중…' : '집행기로 보내기'}
            </button>
          </div>
        )}
        {(idea.stage === 'LIVE' || idea.stage === 'REJECTED') && (
          <p style={sub}>끝난 아이디어다. 되돌리지 않는다 — 다시 하려면 새로 만든다.</p>
        )}
      </div>
    </section>
  );
}

function MemoCard({ memo }: { memo: DeskMemo }) {
  const rejected = memo.verdict === 'REJECT';
  const hold = memo.verdict === 'HOLD';
  return (
    <div
      style={{
        border: '1px solid var(--border)',
        borderLeft: `3px solid ${
          rejected ? 'var(--danger, #dc2626)' : hold ? '#d97706' : 'var(--success, #16a34a)'
        }`,
        borderRadius: 8,
        padding: 10,
        display: 'flex',
        flexDirection: 'column',
        gap: 6,
      }}
    >
      <div style={{ fontWeight: 700 }}>
        {ACTOR_LABEL[memo.actor]} —{' '}
        {memo.verdict === 'ADVANCE' ? '통과' : memo.verdict === 'REJECT' ? '기각' : '보류'}
        <span style={{ fontWeight: 400, color: 'var(--text-muted)', marginLeft: 8, fontSize: '0.8rem' }}>
          {new Date(memo.createdAt).toLocaleString()}
        </span>
      </div>
      {memo.summary && <div>{memo.summary}</div>}
      {/* ★ 주장 전문. 이걸 접어 두면 결론만 보고 결재하게 된다. */}
      {memo.body && (
        <p style={{ whiteSpace: 'pre-wrap', margin: 0, fontSize: '0.9rem' }}>{memo.body}</p>
      )}
      {memo.concerns.length > 0 && (
        <div style={sub}>
          <b>스스로 밝힌 약점</b>
          <ul style={{ margin: '4px 0 0', paddingLeft: 18 }}>
            {memo.concerns.map((c) => (
              <li key={c}>{c}</li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}

function paramText(params: Record<string, unknown>): string {
  const keys = Object.keys(params ?? {});
  if (keys.length === 0) return '';
  return `(${keys.map((k) => `${k}=${String(params[k])}`).join(', ')})`;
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
const h2: React.CSSProperties = { fontSize: '1.05rem', fontWeight: 700, margin: 0 };
const h3: React.CSSProperties = { fontSize: '0.9rem', fontWeight: 700, margin: '6px 0 0' };
const sub: React.CSSProperties = { fontSize: '0.85rem', color: 'var(--text-muted)', margin: 0 };
const input: React.CSSProperties = {
  padding: '8px 10px',
  borderRadius: 8,
  border: '1px solid var(--border)',
  background: 'var(--surface-hover)',
  color: 'inherit',
};
const errorBox: React.CSSProperties = {
  padding: 12,
  borderRadius: 8,
  border: '1px solid var(--danger, #dc2626)',
  color: 'var(--danger, #dc2626)',
  fontSize: '0.85rem',
  whiteSpace: 'pre-wrap',
};

function button(enabled: boolean): React.CSSProperties {
  return {
    padding: '9px 20px',
    borderRadius: 10,
    fontWeight: 600,
    background: enabled ? 'var(--accent)' : 'var(--surface-hover)',
    color: enabled ? 'white' : 'var(--text-muted)',
    cursor: enabled ? 'pointer' : 'not-allowed',
  };
}
