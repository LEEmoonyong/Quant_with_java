import { useEffect, useState } from 'react';
import { api } from '../../api';
import { Btn, Card, ErrorBox, Field, Sub, inputStyle, rowStyle } from './Ui';

/**
 * 그룹 만들기 / 수정 — 집행 콘솔에서 가장 큰 폼.
 *
 * <h3>왜 티커마다 이렇게 많은가</h3>
 *
 * 그룹 하나에 여러 종목을 넣는데, 종목마다 주기도 기간도 비중도 다르다. 그래서 실행
 * 설정이 **티커별**이다 (집행기 D-018). 위쪽 기본값은 티커가 비워 둔 칸에만 쓰인다.
 *
 * <h3>검증은 서버가 한다</h3>
 *
 * 여기서 막지 않고 집행기의 `groups.build()` 가 판정한다. 화면에서 미리 막으면 저쪽 규칙이
 * 바뀔 때 두 곳을 고쳐야 하고, 한쪽만 고쳐지면 "화면은 되는데 저장이 안 되는" 상태가 된다.
 * 대신 <b>서버 오류 문구를 그대로</b> 크게 보여준다.
 */

type Env = 'paper' | 'live';

const TFS = ['1m', '3m', '5m', '15m', '1h', '1d', '1w'];
const ORDER_TYPES = [
  { v: 'LIMIT', t: '지정가' },
  { v: 'MARKETABLE_LIMIT', t: '즉시체결형' },
];
/** 분할 매수/매도 회차를 나누는 기준. 매수+하락=물타기, 매수+상승=불타기. */
const TRIGGERS = [
  { v: 'signal', t: '신호 재발생' },
  { v: 'drop', t: '추가 하락' },
  { v: 'rise', t: '추가 상승' },
];

interface Ticker {
  symbol: string;
  presets: string;
  timeframe: string;
  order_type: string;
  start: string;
  end: string;
  weight_pct: string;
  entry_count: string;
  entry_trigger: string;
  entry_step: string;
  exit_count: string;
  exit_trigger: string;
  exit_step: string;
  stop: boolean;
  strategy: boolean;
  end_of_window: boolean;
  stop_pct: string;
  take_profit_pct: string;
  trailing_pct: string;
  max_bars_held: string;
  atr_period: string;
  atr_stop_mult: string;
  atr_trailing_mult: string;
  chandelier_mult: string;
}

function emptyTicker(defaults: Partial<Ticker> = {}): Ticker {
  return {
    symbol: '',
    presets: '',
    timeframe: '',
    order_type: '',
    start: '',
    end: '',
    weight_pct: '',
    entry_count: '1',
    entry_trigger: 'signal',
    entry_step: '',
    exit_count: '1',
    exit_trigger: 'signal',
    exit_step: '',
    stop: true,
    strategy: true,
    end_of_window: true,
    stop_pct: '',
    take_profit_pct: '',
    trailing_pct: '',
    max_bars_held: '',
    atr_period: '',
    atr_stop_mult: '',
    atr_trailing_mult: '',
    chandelier_mult: '',
    ...defaults,
  };
}

/** 빈 문자열은 보내지 않는다 — 저쪽이 "비움 = 기본값 사용"으로 읽는다. */
function clean(obj: Record<string, unknown>): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(obj)) {
    if (v === '' || v === undefined || v === null) continue;
    out[k] = v;
  }
  return out;
}

export function GroupForm({
  env,
  editing,
  onSaved,
  onCancel,
}: {
  env: Env;
  editing: Record<string, unknown> | null;
  onSaved: () => void;
  onCancel: () => void;
}) {
  const [presets, setPresets] = useState<string[]>([]);
  const [head, setHead] = useState({
    name: '',
    label: '',
    cash: '100000',
    order_type: 'LIMIT',
    timeframe: '1d',
    start: '',
    end: '',
    weight_pct: '20',
    allow_unvalidated: false,
  });
  const [tickers, setTickers] = useState<Ticker[]>([emptyTicker()]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [ok, setOk] = useState('');

  useEffect(() => {
    api
      .executorRead<Record<string, unknown>[] | { presets?: Record<string, unknown>[] }>('presets')
      .then((p) => {
        const rows = Array.isArray(p) ? p : (p.presets ?? []);
        setPresets(rows.map((r) => String(r.name ?? '')).filter(Boolean));
      })
      .catch(() => setPresets([]));
  }, []);

  // 수정 버튼을 누르면 그 그룹을 폼에 싣는다.
  useEffect(() => {
    if (!editing) return;
    const d = (editing.defaults ?? {}) as Record<string, unknown>;
    setHead({
      name: String(editing.name ?? ''),
      label: String(editing.label ?? ''),
      cash: String(editing.cash ?? '100000'),
      order_type: String(d.order_type ?? 'LIMIT'),
      timeframe: String(d.timeframe ?? '1d'),
      start: String(d.start ?? ''),
      end: String(d.end ?? ''),
      weight_pct: String(d.weight_pct ?? '20'),
      allow_unvalidated: Boolean(editing.allow_unvalidated),
    });
    const rows = (editing.tickers ?? []) as Record<string, unknown>[];
    if (Array.isArray(rows) && rows.length > 0) {
      setTickers(
        rows.map((r) => {
          const entry = (r.entry ?? {}) as Record<string, unknown>;
          const exit = (r.exit ?? {}) as Record<string, unknown>;
          const exitScale = (exit.scale ?? {}) as Record<string, unknown>;
          return emptyTicker({
            symbol: String(r.symbol ?? ''),
            presets: Array.isArray(r.presets) ? (r.presets as string[]).join(',') : String(r.presets ?? ''),
            timeframe: String(r.timeframe ?? ''),
            order_type: String(r.order_type ?? ''),
            start: String(r.start ?? ''),
            end: String(r.end ?? ''),
            weight_pct: String(r.weight_pct ?? ''),
            entry_count: String(entry.count ?? '1'),
            entry_trigger: String(entry.trigger ?? 'signal'),
            entry_step: String(entry.step ?? ''),
            exit_count: String(exitScale.count ?? '1'),
            exit_trigger: String(exitScale.trigger ?? 'signal'),
            exit_step: String(exitScale.step ?? ''),
            stop: exit.stop !== false,
            strategy: exit.strategy !== false,
            end_of_window: exit.end_of_window !== false,
            stop_pct: String(exit.stop_pct ?? ''),
            take_profit_pct: String(exit.take_profit_pct ?? ''),
            trailing_pct: String(exit.trailing_pct ?? ''),
            max_bars_held: String(exit.max_bars_held ?? ''),
            atr_period: String(exit.atr_period ?? ''),
            atr_stop_mult: String(exit.atr_stop_mult ?? ''),
            atr_trailing_mult: String(exit.atr_trailing_mult ?? ''),
            chandelier_mult: String(exit.chandelier_mult ?? ''),
          });
        })
      );
    }
  }, [editing]);

  function setTicker(i: number, patch: Partial<Ticker>) {
    setTickers((rows) => rows.map((r, idx) => (idx === i ? { ...r, ...patch } : r)));
  }

  async function save() {
    setBusy(true);
    setError('');
    setOk('');
    try {
      const body = {
        name: head.name,
        label: head.label || head.name,
        env,
        cash: head.cash,
        allow_unvalidated: head.allow_unvalidated,
        defaults: clean({
          order_type: head.order_type,
          timeframe: head.timeframe,
          start: head.start,
          end: head.end,
          weight_pct: head.weight_pct,
        }),
        tickers: tickers
          .filter((t) => t.symbol.trim())
          .map((t) =>
            clean({
              symbol: t.symbol.trim().toUpperCase(),
              presets: t.presets
                .split(',')
                .map((s) => s.trim())
                .filter(Boolean),
              timeframe: t.timeframe,
              order_type: t.order_type,
              start: t.start,
              end: t.end,
              weight_pct: t.weight_pct,
              entry: clean({ count: t.entry_count, trigger: t.entry_trigger, step: t.entry_step }),
              exit: clean({
                scale: clean({ count: t.exit_count, trigger: t.exit_trigger, step: t.exit_step }),
                // 체크박스는 false 도 뜻이 있으므로 clean 을 통과시키지 않는다.
                stop: t.stop,
                strategy: t.strategy,
                end_of_window: t.end_of_window,
                stop_pct: t.stop_pct,
                take_profit_pct: t.take_profit_pct,
                trailing_pct: t.trailing_pct,
                max_bars_held: t.max_bars_held,
                atr_period: t.atr_period,
                atr_stop_mult: t.atr_stop_mult,
                atr_trailing_mult: t.atr_trailing_mult,
                chandelier_mult: t.chandelier_mult,
              }),
            })
          ),
      };
      await api.executorWrite('groups/save', body);
      setOk(`저장됨: ${head.name}`);
      onSaved();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card
      title={editing ? `그룹 수정 — ${String(editing.name ?? '')}` : '그룹 만들기'}
      right={editing ? <Btn tone="plain" onClick={onCancel}>새로 만들기</Btn> : undefined}
    >
      <div style={rowStyle}>
        <Field label="ID" width={140} hint="파일명이 된다">
          <input style={inputStyle} value={head.name} onChange={(e) => setHead({ ...head, name: e.target.value })} placeholder="my-group" />
        </Field>
        <Field label="이름" width={160}>
          <input style={inputStyle} value={head.label} onChange={(e) => setHead({ ...head, label: e.target.value })} placeholder="내 그룹" />
        </Field>
        <Field label="자본" width={130} hint="비율(%)의 분모">
          <input style={inputStyle} value={head.cash} onChange={(e) => setHead({ ...head, cash: e.target.value })} />
        </Field>
      </div>

      {/* ── 기본값 ─────────────────────────────────────────── */}
      <fieldset style={fieldset}>
        <legend style={legend}>기본값 (티커가 비워 두면 이 값)</legend>
        <div style={rowStyle}>
          <Field label="주문유형" width={150}>
            <select style={inputStyle} value={head.order_type} onChange={(e) => setHead({ ...head, order_type: e.target.value })}>
              {ORDER_TYPES.map((o) => (
                <option key={o.v} value={o.v}>{o.t}</option>
              ))}
            </select>
          </Field>
          <Field label="TF" width={90}>
            <select style={inputStyle} value={head.timeframe} onChange={(e) => setHead({ ...head, timeframe: e.target.value })}>
              {TFS.map((t) => (
                <option key={t} value={t}>{t}</option>
              ))}
            </select>
          </Field>
          <Field label="시작" width={140}>
            <input type="date" style={inputStyle} value={head.start} onChange={(e) => setHead({ ...head, start: e.target.value })} />
          </Field>
          <Field label="종료" width={140}>
            <input type="date" style={inputStyle} value={head.end} onChange={(e) => setHead({ ...head, end: e.target.value })} />
          </Field>
          <Field label="비율%" width={90}>
            <input style={inputStyle} value={head.weight_pct} onChange={(e) => setHead({ ...head, weight_pct: e.target.value })} />
          </Field>
        </div>
        <Sub>
          <b>종료일은 "정리하는 날"이다</b> — 그날부터는 새로 사지 않고, 보유가 있으면 청산한다.
          그래서 시작·종료를 <b>같은 날로 두면 단 하루도 매수하지 못한다.</b> 하루만 매매하려면
          종료일을 그 <b>다음 날</b>로. 기간은 필수다.
        </Sub>
      </fieldset>

      {/* ── 티커별 ─────────────────────────────────────────── */}
      <fieldset style={fieldset}>
        <legend style={legend}>티커별 설정 ({tickers.length})</legend>
        {tickers.map((t, i) => (
          <TickerRow
            key={i}
            index={i}
            ticker={t}
            presets={presets}
            onChange={(patch) => setTicker(i, patch)}
            onRemove={() => setTickers((rows) => rows.filter((_, idx) => idx !== i))}
          />
        ))}
        <Btn tone="plain" onClick={() => setTickers((rows) => [...rows, emptyTicker()])}>
          + 티커 추가
        </Btn>
        <Sub>
          비워 둔 칸은 위의 기본값을 쓴다. 분할 매수/매도는 <b>신호 재발생</b>·<b>추가 하락</b>·
          <b>추가 상승</b>으로 회차를 나눈다 (매수+하락=물타기, 매수+상승=불타기,
          매도+하락=손실 축소, 매도+상승=이익 실현). <b>매도 조건을 전부 끄면 저장되지 않는다</b> —
          들어간 뒤 나올 방법이 없다.
        </Sub>
      </fieldset>

      {/* ── 검증 건너뛰기 ───────────────────────────────────── */}
      <fieldset style={{ ...fieldset, borderColor: head.allow_unvalidated ? 'var(--warning)' : 'var(--border)' }}>
        <legend style={legend}>검증 건너뛰기 (모의계좌 전용)</legend>
        <label style={{ display: 'flex', gap: 8, alignItems: 'center', fontSize: '0.85rem' }}>
          <input
            type="checkbox"
            checked={head.allow_unvalidated}
            onChange={(e) => setHead({ ...head, allow_unvalidated: e.target.checked })}
          />
          자바 검증 없이 이 그룹을 돌린다
        </label>
        <Sub>
          평소에는 <b>자바에서 검증한 전략만</b> 자동매매에 들어간다. 이걸 켜면 그 확인을
          건너뛴다 — 방금 만든 전략의 <b>배선을 바로 확인할 때</b> 쓴다.{' '}
          <b>실계좌에서는 켜져 있어도 거부된다.</b>
        </Sub>
      </fieldset>

      <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
        <Btn onClick={save} disabled={busy || !head.name}>
          {busy ? '저장 중…' : '저장'}
        </Btn>
        {ok && <Sub>{ok}</Sub>}
      </div>
      <ErrorBox>{error}</ErrorBox>
    </Card>
  );
}

// ---------------------------------------------------------------- 티커 한 줄

function TickerRow({
  index,
  ticker,
  presets,
  onChange,
  onRemove,
}: {
  index: number;
  ticker: Ticker;
  presets: string[];
  onChange: (patch: Partial<Ticker>) => void;
  onRemove: () => void;
}) {
  const [open, setOpen] = useState(index === 0);
  const listId = `presets-${index}`;

  return (
    <div style={{ border: '1px solid var(--border)', borderRadius: 8, padding: 10, marginBottom: 8 }}>
      <div style={rowStyle}>
        <Field label="종목" width={100}>
          <input
            style={inputStyle}
            value={ticker.symbol}
            onChange={(e) => onChange({ symbol: e.target.value.toUpperCase() })}
            placeholder="AAPL"
          />
        </Field>
        <Field label="전략(쉼표)" width={220} hint="검증 기록이 있어야 들어간다">
          <input
            style={inputStyle}
            list={listId}
            value={ticker.presets}
            onChange={(e) => onChange({ presets: e.target.value })}
            placeholder="sma-cross"
          />
          <datalist id={listId}>
            {presets.map((p) => (
              <option key={p} value={p} />
            ))}
          </datalist>
        </Field>
        <Field label="비율%" width={80}>
          <input style={inputStyle} value={ticker.weight_pct} onChange={(e) => onChange({ weight_pct: e.target.value })} placeholder="기본값" />
        </Field>
        <Field label="TF" width={90}>
          <select style={inputStyle} value={ticker.timeframe} onChange={(e) => onChange({ timeframe: e.target.value })}>
            <option value="">기본값</option>
            {TFS.map((t) => (
              <option key={t} value={t}>{t}</option>
            ))}
          </select>
        </Field>
        <Btn tone="plain" onClick={() => setOpen((v) => !v)}>
          {open ? '접기' : '자세히'}
        </Btn>
        <Btn tone="plain" onClick={onRemove}>삭제</Btn>
      </div>

      {open && (
        <div style={{ marginTop: 8, display: 'flex', flexDirection: 'column', gap: 8 }}>
          <div style={rowStyle}>
            <Field label="주문유형" width={150}>
              <select style={inputStyle} value={ticker.order_type} onChange={(e) => onChange({ order_type: e.target.value })}>
                <option value="">기본값</option>
                {ORDER_TYPES.map((o) => (
                  <option key={o.v} value={o.v}>{o.t}</option>
                ))}
              </select>
            </Field>
            <Field label="시작" width={140}>
              <input type="date" style={inputStyle} value={ticker.start} onChange={(e) => onChange({ start: e.target.value })} />
            </Field>
            <Field label="종료" width={140}>
              <input type="date" style={inputStyle} value={ticker.end} onChange={(e) => onChange({ end: e.target.value })} />
            </Field>
          </div>

          <div style={rowStyle}>
            <strong style={groupLabel}>분할 매수</strong>
            <Field label="회차" width={70}>
              <input style={inputStyle} value={ticker.entry_count} onChange={(e) => onChange({ entry_count: e.target.value })} />
            </Field>
            <Field label="트리거" width={130}>
              <select style={inputStyle} value={ticker.entry_trigger} onChange={(e) => onChange({ entry_trigger: e.target.value })}>
                {TRIGGERS.map((t) => (
                  <option key={t.v} value={t.v}>{t.t}</option>
                ))}
              </select>
            </Field>
            <Field label="간격%" width={80}>
              <input style={inputStyle} value={ticker.entry_step} onChange={(e) => onChange({ entry_step: e.target.value })} />
            </Field>
          </div>

          <div style={rowStyle}>
            <strong style={groupLabel}>분할 매도</strong>
            <Field label="회차" width={70}>
              <input style={inputStyle} value={ticker.exit_count} onChange={(e) => onChange({ exit_count: e.target.value })} />
            </Field>
            <Field label="트리거" width={130}>
              <select style={inputStyle} value={ticker.exit_trigger} onChange={(e) => onChange({ exit_trigger: e.target.value })}>
                {TRIGGERS.map((t) => (
                  <option key={t.v} value={t.v}>{t.t}</option>
                ))}
              </select>
            </Field>
            <Field label="간격%" width={80}>
              <input style={inputStyle} value={ticker.exit_step} onChange={(e) => onChange({ exit_step: e.target.value })} />
            </Field>
          </div>

          <div style={rowStyle}>
            <strong style={groupLabel}>매도 조건</strong>
            {([
              ['stop', '손절'],
              ['strategy', '전략 청산'],
              ['end_of_window', '종료일 청산'],
            ] as const).map(([k, t]) => (
              <label key={k} style={{ display: 'flex', gap: 5, alignItems: 'center', fontSize: '0.8rem' }}>
                <input type="checkbox" checked={ticker[k]} onChange={(e) => onChange({ [k]: e.target.checked } as Partial<Ticker>)} />
                {t}
              </label>
            ))}
            <Sub>전부 끄면 저장되지 않는다.</Sub>
          </div>

          <div style={rowStyle}>
            <strong style={groupLabel}>보호 청산</strong>
            <Field label="손절%" width={80}>
              <input style={inputStyle} value={ticker.stop_pct} onChange={(e) => onChange({ stop_pct: e.target.value })} />
            </Field>
            <Field label="익절%" width={80}>
              <input style={inputStyle} value={ticker.take_profit_pct} onChange={(e) => onChange({ take_profit_pct: e.target.value })} />
            </Field>
            <Field label="트레일링%" width={95}>
              <input style={inputStyle} value={ticker.trailing_pct} onChange={(e) => onChange({ trailing_pct: e.target.value })} />
            </Field>
            <Field label="최대보유(봉)" width={105}>
              <input style={inputStyle} value={ticker.max_bars_held} onChange={(e) => onChange({ max_bars_held: e.target.value })} />
            </Field>
          </div>

          <div style={rowStyle}>
            <strong style={groupLabel}>ATR</strong>
            <Field label="기간" width={70}>
              <input style={inputStyle} value={ticker.atr_period} onChange={(e) => onChange({ atr_period: e.target.value })} />
            </Field>
            <Field label="손절 배수" width={90}>
              <input style={inputStyle} value={ticker.atr_stop_mult} onChange={(e) => onChange({ atr_stop_mult: e.target.value })} />
            </Field>
            <Field label="트레일링 배수" width={110}>
              <input style={inputStyle} value={ticker.atr_trailing_mult} onChange={(e) => onChange({ atr_trailing_mult: e.target.value })} />
            </Field>
            <Field label="샹들리에 배수" width={110}>
              <input style={inputStyle} value={ticker.chandelier_mult} onChange={(e) => onChange({ chandelier_mult: e.target.value })} />
            </Field>
            {/* ★ 퍼센트가 아니라 배수다. 3 을 3% 로 읽으면 손절이 100배 좁아진다. */}
            <Sub>ATR 값은 <b>퍼센트가 아니라 배수</b>다.</Sub>
          </div>
        </div>
      )}
    </div>
  );
}

const fieldset: React.CSSProperties = {
  border: '1px solid var(--border)',
  borderRadius: 8,
  padding: 10,
  margin: 0,
};
const legend: React.CSSProperties = { fontSize: '0.8rem', color: 'var(--text-muted)', padding: '0 6px' };
const groupLabel: React.CSSProperties = { fontSize: '0.8rem', minWidth: 72, paddingBottom: 6 };
