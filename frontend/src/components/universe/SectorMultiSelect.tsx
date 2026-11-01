import { useState, useEffect } from 'react';
import { api } from '../../api';

interface SectorMultiSelectProps {
  value: string[];
  onChange: (sectors: string[]) => void;
  disabled?: boolean;
}

export function SectorMultiSelect({ value, onChange, disabled }: SectorMultiSelectProps) {
  const [sectors, setSectors] = useState<string[]>([]);

  useEffect(() => {
    api.getUniverseSectors().then(setSectors).catch(() => setSectors([]));
  }, []);

  const toggle = (sector: string) => {
    // 수정 전/후 모두 "있으면 제거, 없으면 추가" 토글 로직.
    // (버그1) 상위에서 단일 선택으로 덮어쓰는 경우가 있어도, 이 컴포넌트 자체는 toggle이 동작하도록 유지한다.
    if (value.includes(sector)) {
      onChange(value.filter((s) => s !== sector));
    } else {
      onChange([...value, sector]);
    }
  };

  const allSectors = Array.from(new Set([...(value ?? []), ...(sectors ?? [])]));
  const isLegacy = (s: string) => !(sectors ?? []).includes(s);

  return (
    <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
      {allSectors.map((sector) => (
        <label
          key={sector}
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: 6,
            padding: '6px 12px',
            background: value.includes(sector) ? 'var(--accent)' : 'var(--surface-hover)',
            color: value.includes(sector) ? 'white' : 'var(--text)',
            borderRadius: 8,
            cursor: disabled ? 'not-allowed' : 'pointer',
            opacity: disabled ? 0.6 : 1,
          }}
        >
          <input
            type="checkbox"
            checked={value.includes(sector)}
            onChange={() => toggle(sector)}
            disabled={disabled}
            style={{ margin: 0 }}
          />
          <span style={{ fontSize: '0.9rem' }}>
            {value.includes(sector) ? '✓ ' : ''}
            {sector}
            {isLegacy(sector) ? <span style={{ marginLeft: 6, opacity: 0.9 }}>(legacy)</span> : null}
          </span>
        </label>
      ))}
    </div>
  );
}
