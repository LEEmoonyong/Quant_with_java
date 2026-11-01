import type { BarDto } from '../types';

/**
 * CSV 문자열 파싱 → BarDto[]
 * 형식: timestamp,open,high,low,close,volume (헤더可选)
 */
export function parseCsvBars(csv: string): BarDto[] {
  const lines = csv.trim().split(/\r?\n/).filter((l) => l.trim());
  if (lines.length === 0) return [];

  const first = lines[0].toLowerCase();
  const hasHeader = first.includes('timestamp') || first.includes('date') || first.includes('open');
  const start = hasHeader ? 1 : 0;

  const bars: BarDto[] = [];
  for (let i = start; i < lines.length; i++) {
    const parts = lines[i].split(',').map((p) => p.trim());
    if (parts.length < 6) continue;

    const ts = parseTimestamp(parts[0]);
    const open = parseFloat(parts[1]);
    const high = parseFloat(parts[2]);
    const low = parseFloat(parts[3]);
    const close = parseFloat(parts[4]);
    const volume = parseInt(parts[5], 10) || 0;

    if (isNaN(open) || isNaN(high) || isNaN(low) || isNaN(close)) continue;

    bars.push({
      timestamp: ts,
      open,
      high,
      low,
      close,
      volume: isNaN(volume) ? 0 : volume,
    });
  }
  return bars;
}

function parseTimestamp(s: string): string {
  if (/^\d{4}-\d{2}-\d{2}T/.test(s)) return s;
  if (/^\d{4}-\d{2}-\d{2}/.test(s)) return s.length > 10 ? s : s + 'T09:00:00';
  const d = new Date(s);
  return isNaN(d.getTime()) ? new Date().toISOString().slice(0, 19) : d.toISOString().slice(0, 19);
}
