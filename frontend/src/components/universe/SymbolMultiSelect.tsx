import { useState, useCallback, useRef, useEffect } from 'react';
import { api } from '../../api';
import type { SymbolInfo } from '../../types';

interface SymbolMultiSelectProps {
  value: string[];
  onChange: (symbols: string[]) => void;
  disabled?: boolean;
  placeholder?: string;
}

export function SymbolMultiSelect({ value, onChange, disabled, placeholder = '티커 또는 종목명 검색' }: SymbolMultiSelectProps) {
  const [query, setQuery] = useState('');
  const [suggestions, setSuggestions] = useState<SymbolInfo[]>([]);
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);

  const fetchSuggestions = useCallback(async (q: string) => {
    if (q.trim().length === 0) {
      const list = await api.getSymbols();
      setSuggestions(list.slice(0, 20));
      return;
    }
    const list = await api.searchSymbols(q);
    setSuggestions(list);
  }, []);

  useEffect(() => {
    const t = setTimeout(() => fetchSuggestions(query), 200);
    return () => clearTimeout(t);
  }, [query, fetchSuggestions]);

  useEffect(() => {
    const handler = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener('mousedown', handler);
    return () => document.removeEventListener('mousedown', handler);
  }, []);

  const add = (s: SymbolInfo) => {
    if (value.includes(s.ticker)) return;
    onChange([...value, s.ticker]);
    setQuery('');
    setOpen(false);
  };

  const remove = (ticker: string) => {
    onChange(value.filter((t) => t !== ticker));
  };

  return (
    <div ref={ref} style={{ position: 'relative' }}>
      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6, alignItems: 'center', minHeight: 36, padding: '4px 8px', border: '1px solid var(--border)', borderRadius: 8, background: disabled ? 'var(--bg)' : 'var(--surface)' }}>
        {value.map((ticker) => (
          <span
            key={ticker}
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: 4,
              padding: '2px 8px',
              background: 'var(--accent)',
              color: 'white',
              borderRadius: 6,
              fontSize: '0.85rem',
            }}
          >
            {ticker}
            {!disabled && (
              <button type="button" onClick={() => remove(ticker)} style={{ background: 'none', border: 'none', color: 'inherit', cursor: 'pointer', padding: 0, fontSize: '1rem', lineHeight: 1 }} aria-label="제거">
                ×
              </button>
            )}
          </span>
        ))}
        {!disabled && (
          <input
            type="text"
            value={query}
            onChange={(e) => { setQuery(e.target.value); setOpen(true); }}
            onFocus={() => setOpen(true)}
            placeholder={value.length === 0 ? placeholder : ''}
            style={{ flex: 1, minWidth: 120, border: 'none', background: 'transparent', outline: 'none', fontSize: '0.9rem' }}
          />
        )}
      </div>
      {open && !disabled && (suggestions.length > 0 || query.length > 0) && (
        <ul style={{ position: 'absolute', top: '100%', left: 0, right: 0, margin: 0, padding: 0, listStyle: 'none', background: 'var(--surface)', border: '1px solid var(--border)', borderRadius: 8, maxHeight: 220, overflow: 'auto', zIndex: 10, boxShadow: '0 4px 12px rgba(0,0,0,0.15)' }}>
          {suggestions.map((s) => (
            <li
              key={s.ticker}
              style={{ padding: '8px 12px', cursor: 'pointer', opacity: value.includes(s.ticker) ? 0.6 : 1 }}
              onClick={() => add(s)}
            >
              <strong>{s.ticker}</strong> {s.name}{s.exchange ? ` (${s.exchange})` : ''}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
