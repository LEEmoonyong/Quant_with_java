import { useState, useMemo } from 'react';
import type { TradeDto } from '../types';

type SortKey = keyof TradeDto | '';
type SortDir = 'asc' | 'desc';

interface Props {
  trades: TradeDto[];
  title?: string;
}

function formatDate(iso: string): string {
  try {
    const d = new Date(iso);
    return d.toLocaleString('ko-KR', { dateStyle: 'short', timeStyle: 'short' });
  } catch {
    return iso;
  }
}

const DISPLAY_LIMIT = 150;

export function TradeTable({ trades, title = '거래 내역' }: Props) {
  const [sortKey, setSortKey] = useState<SortKey>('');
  const [sortDir, setSortDir] = useState<SortDir>('desc');
  const [filterPnL, setFilterPnL] = useState<'all' | 'win' | 'loss'>('all');
  const [filterSide, setFilterSide] = useState<'all' | 'LONG' | 'SHORT'>('all');
  const [showAll, setShowAll] = useState(false);

  const handleSort = (key: SortKey) => {
    if (sortKey === key) {
      setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'));
    } else {
      setSortKey(key);
      setSortDir('desc');
    }
  };

  const filtered = useMemo(() => {
    let list = trades;
    if (filterPnL === 'win') list = list.filter((t) => t.pnl > 0);
    if (filterPnL === 'loss') list = list.filter((t) => t.pnl <= 0);
    if (filterSide !== 'all') list = list.filter((t) => t.side === filterSide);
    return list;
  }, [trades, filterPnL, filterSide]);

  const sorted = useMemo(() => {
    if (!sortKey) return filtered;
    return [...filtered].sort((a, b) => {
      const av = a[sortKey as keyof TradeDto];
      const bv = b[sortKey as keyof TradeDto];
      const cmp =
        typeof av === 'number' && typeof bv === 'number'
          ? av - bv
          : String(av).localeCompare(String(bv));
      return sortDir === 'asc' ? cmp : -cmp;
    });
  }, [filtered, sortKey, sortDir]);

  if (trades.length === 0) return null;

  const Th = ({ k, label }: { k: SortKey; label: string }) => (
    <th
      style={{ padding: 8, textAlign: 'left', cursor: 'pointer', userSelect: 'none' }}
      onClick={() => handleSort(k)}
    >
      {label} {sortKey === k && (sortDir === 'asc' ? '↑' : '↓')}
    </th>
  );

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8, marginBottom: 8 }}>
        <h4 style={{ margin: 0 }}>{title}</h4>
        <div style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}>
          <span style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>필터:</span>
          <select
            value={filterPnL}
            onChange={(e) => setFilterPnL(e.target.value as 'all' | 'win' | 'loss')}
            style={{ padding: '4px 8px', fontSize: '0.85rem' }}
          >
            <option value="all">전체</option>
            <option value="win">승리</option>
            <option value="loss">손실</option>
          </select>
          <select
            value={filterSide}
            onChange={(e) => setFilterSide(e.target.value as 'all' | 'LONG' | 'SHORT')}
            style={{ padding: '4px 8px', fontSize: '0.85rem' }}
          >
            <option value="all">전체</option>
            <option value="LONG">롱</option>
            <option value="SHORT">숏</option>
          </select>
        </div>
      </div>
      <div style={{ overflowX: 'auto' }}>
        <table style={{ borderCollapse: 'collapse', width: '100%', fontSize: '0.85rem' }}>
          <thead>
            <tr style={{ borderBottom: '2px solid var(--border)' }}>
              <Th k="entryTime" label="진입시점" />
              <Th k="exitTime" label="청산시점" />
              <Th k="side" label="방향" />
              <Th k="entryPrice" label="진입가" />
              <Th k="exitPrice" label="청산가" />
              <Th k="quantity" label="수량" />
              <Th k="holdingDays" label="보유일" />
              <Th k="pnl" label="손익" />
              <Th k="pnlPct" label="수익률(%)" />
              <Th k="" label="수수료" />
            </tr>
          </thead>
          <tbody>
            {(showAll ? sorted : sorted.slice(0, DISPLAY_LIMIT)).map((t, i) => (
              <tr key={i} style={{ borderBottom: '1px solid var(--border)' }}>
                <td style={{ padding: 8 }}>{formatDate(t.entryTime)}</td>
                <td style={{ padding: 8 }}>
                  {formatDate(t.exitTime)}{' '}
                  {t.isForceClose ? <span style={{ marginLeft: 6, color: '#FFA500' }}>※ 종료 시점 청산</span> : null}
                </td>
                <td style={{ padding: 8, color: t.side === 'LONG' ? 'var(--success)' : 'var(--accent)' }}>
                  {t.side}
                </td>
                <td style={{ padding: 8, textAlign: 'right' }}>{t.entryPrice.toLocaleString()}</td>
                <td style={{ padding: 8, textAlign: 'right' }}>{t.exitPrice.toLocaleString()}</td>
                <td style={{ padding: 8, textAlign: 'right' }}>{t.quantity.toLocaleString()}</td>
                <td style={{ padding: 8, textAlign: 'right' }}>{t.holdingDays}일</td>
                <td
                  style={{
                    padding: 8,
                    textAlign: 'right',
                    color: t.pnl >= 0 ? 'var(--success)' : 'var(--error)',
                  }}
                >
                  {t.pnl >= 0 ? '+' : ''}{t.pnl.toLocaleString(undefined, { minimumFractionDigits: 2 })}
                </td>
                <td
                  style={{
                    padding: 8,
                    textAlign: 'right',
                    color: t.pnlPct >= 0 ? 'var(--success)' : 'var(--error)',
                  }}
                >
                  {t.pnlPct >= 0 ? '+' : ''}{t.pnlPct.toFixed(2)}%
                </td>
                <td style={{ padding: 8, textAlign: 'right', color: 'var(--text-muted)' }}>
                  {(t.entryFee + t.exitFee).toLocaleString(undefined, { minimumFractionDigits: 2 })}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <div style={{ marginTop: 8, fontSize: '0.8rem', color: 'var(--text-muted)', display: 'flex', alignItems: 'center', gap: 8 }}>
        총 {trades.length}건 (필터 후 {sorted.length}건)
        {sorted.length > DISPLAY_LIMIT && (
          <button
            type="button"
            onClick={() => setShowAll((v) => !v)}
            style={{ padding: '2px 8px', fontSize: '0.8rem', cursor: 'pointer' }}
          >
            {showAll ? '접기' : `전체 보기 (${sorted.length}건)`}
          </button>
        )}
      </div>
    </div>
  );
}
