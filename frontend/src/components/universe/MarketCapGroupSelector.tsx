import type { MarketCapGroup } from '../../types';

interface MarketCapGroupSelectorProps {
  value: MarketCapGroup | null;
  onChange: (g: MarketCapGroup) => void;
  disabled?: boolean;
}

const OPTIONS: { value: MarketCapGroup; label: string }[] = [
  { value: 'TOP', label: '상위 시가총액 대표 종목 10개' },
  { value: 'MID', label: '중위 시가총액 대표 종목 10개' },
  { value: 'SMALL', label: '하위 시가총액 대표 종목 10개' },
];

export function MarketCapGroupSelector({ value, onChange, disabled }: MarketCapGroupSelectorProps) {
  return (
    <div>
      <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 6 }}>시가총액 그룹</label>
      <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }}>
        {OPTIONS.map((opt) => (
          <label key={opt.value} style={{ display: 'flex', alignItems: 'center', gap: 6, cursor: disabled ? 'not-allowed' : 'pointer' }}>
            <input
              type="radio"
              name="market-cap-group"
              checked={value === opt.value}
              onChange={() => onChange(opt.value)}
              disabled={disabled}
            />
            <span>{opt.label}</span>
          </label>
        ))}
      </div>
    </div>
  );
}
