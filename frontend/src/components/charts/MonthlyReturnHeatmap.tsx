interface Props {
  monthlyReturns: Record<string, number>;
  title?: string;
}

const DISPLAY_CLAMP = { min: -100, max: 500 };

/** 극단치 clamp 후 표시 (예: -99.2% → -100%↑, +12266% → 500%↑) */
function formatMonthlyPct(pct: number): string {
  if (pct === undefined || !Number.isFinite(pct)) return '-';
  if (pct < DISPLAY_CLAMP.min) return `${DISPLAY_CLAMP.min}%↓`;
  if (pct > DISPLAY_CLAMP.max) return `${DISPLAY_CLAMP.max}%↑`;
  return `${pct >= 0 ? '+' : ''}${pct.toFixed(1)}%`;
}

/** heatmap 색상용 (clamped) */
function getHeatColor(pct: number): string {
  const c = Math.max(DISPLAY_CLAMP.min, Math.min(DISPLAY_CLAMP.max, pct));
  if (c >= 5) return 'rgba(63, 185, 80, 0.85)';
  if (c >= 2) return 'rgba(63, 185, 80, 0.65)';
  if (c > 0) return 'rgba(63, 185, 80, 0.4)';
  if (c === 0) return 'var(--surface-hover)';
  if (c > -2) return 'rgba(248, 81, 73, 0.4)';
  if (c > -5) return 'rgba(248, 81, 73, 0.65)';
  return 'rgba(248, 81, 73, 0.85)';
}

export function MonthlyReturnHeatmap({ monthlyReturns, title = '월별 수익률' }: Props) {
  const entries = Object.entries(monthlyReturns);
  if (entries.length === 0) return null;

  // year-month 정렬
  const sorted = [...entries].sort(([a], [b]) => a.localeCompare(b));
  const byYear = new Map<string, { month: string; pct: number }[]>();
  for (const [key, pct] of sorted) {
    const [year, month] = key.split('-');
    if (!byYear.has(year)) byYear.set(year, []);
    byYear.get(year)!.push({ month, pct });
  }
  const years = Array.from(byYear.keys()).sort();
  const months = ['01', '02', '03', '04', '05', '06', '07', '08', '09', '10', '11', '12'];

  return (
    <div>
      {title && <h4 style={{ margin: '0 0 0.5rem', fontSize: '0.95rem' }}>{title}</h4>}
      <div style={{ overflowX: 'auto' }}>
        <table style={{ borderCollapse: 'collapse', fontSize: '0.75rem', minWidth: 320 }}>
          <thead>
            <tr>
              <th style={{ padding: 4, textAlign: 'left', color: 'var(--text-muted)', fontWeight: 500 }}>
                연도
              </th>
              {months.map((m) => (
                <th key={m} style={{ padding: 4, textAlign: 'center', color: 'var(--text-muted)', fontWeight: 500 }}>
                  {parseInt(m, 10)}월
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {years.map((year) => {
              const row = new Map(byYear.get(year)!.map((x) => [x.month, x.pct]));
              return (
                <tr key={year}>
                  <td style={{ padding: 4, color: 'var(--text-muted)' }}>{year}</td>
                  {months.map((m) => {
                    const pct = row.get(m);
                    const display = pct !== undefined ? formatMonthlyPct(pct) : '-';
                    const bg = pct !== undefined ? getHeatColor(pct) : 'transparent';
                    return (
                      <td
                        key={m}
                        style={{
                          padding: 4,
                          textAlign: 'center',
                          background: bg,
                          borderRadius: 4,
                          minWidth: 44,
                        }}
                        title={pct !== undefined ? `${year}-${m}: ${display}` : undefined}
                      >
                        {display}
                      </td>
                    );
                  })}
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <div style={{ display: 'flex', gap: '1rem', marginTop: 8, fontSize: '0.7rem', color: 'var(--text-muted)' }}>
        <span style={{ display: 'flex', alignItems: 'center', gap: 4 }}>
          <span style={{ width: 12, height: 12, background: 'rgba(248, 81, 73, 0.7)', borderRadius: 2 }} /> 손실
        </span>
        <span style={{ display: 'flex', alignItems: 'center', gap: 4 }}>
          <span style={{ width: 12, height: 12, background: 'rgba(63, 185, 80, 0.7)', borderRadius: 2 }} /> 수익
        </span>
      </div>
    </div>
  );
}
