import { useState, useEffect } from 'react';
import { api } from '../../api';
import type { IndustryDto } from '../../types';

interface IndustrySelectorProps {
  value: string | null;
  onChange: (industry: string) => void;
  sectorFilter?: string | null;
  disabled?: boolean;
}

export function IndustrySelector({ value, onChange, sectorFilter, disabled }: IndustrySelectorProps) {
  const [industries, setIndustries] = useState<IndustryDto[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setLoading(true);
    api
      .getIndustries(sectorFilter ?? undefined)
      .then(setIndustries)
      .catch(() => setIndustries([]))
      .finally(() => setLoading(false));
  }, [sectorFilter]);

  if (loading) {
    return <div style={{ fontSize: '0.9rem', color: 'var(--text-muted)' }}>산업 목록 로딩 중...</div>;
  }

  if (industries.length === 0) {
    return <div style={{ fontSize: '0.9rem', color: 'var(--text-muted)' }}>표시할 산업이 없습니다.</div>;
  }

  return (
    <div>
      <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 6 }}>산업 선택</label>
      <select
        value={value ?? ''}
        onChange={(e) => onChange(e.target.value || '')}
        disabled={disabled}
        style={{
          width: '100%',
          maxWidth: 400,
          padding: '8px 12px',
          fontSize: '0.9rem',
          borderRadius: 8,
          border: '1px solid var(--border, #ddd)',
          background: 'var(--surface)',
        }}
      >
        <option value="">-- 산업 선택 --</option>
        {industries.map((ind) => (
          <option key={ind.value} value={ind.value}>
            {ind.label} {ind.sector ? `(${ind.sector})` : ''}
          </option>
        ))}
      </select>
    </div>
  );
}
