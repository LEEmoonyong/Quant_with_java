import { useEffect, useState } from 'react';
import { api } from '../../api';
import type { IndustryDto } from '../../types';

interface IndustryMultiSelectProps {
  sector: string;
  value: string[];
  onChange: (industries: string[]) => void;
  disabled?: boolean;
}

/**
 * 섹터별 industry 멀티 선택 컴포넌트.
 * - 'ANY' 옵션 지원 (해당 섹터 전체를 의미)
 * - (변경) ANY와 구체 industry를 동시에 선택할 수 있음.
 *   - 수정 전: 구체 industry를 고르면 ANY를 자동 해제하여 "섹터 전체 + 특정 산업 추가"를 만들 수 없었음.
 *   - 수정 후: ANY와 구체 industry를 각각 toggle로 관리(있으면 제거/없으면 추가)하여 동시 선택 가능.
 */
export function IndustryMultiSelect({ sector, value, onChange, disabled }: IndustryMultiSelectProps) {
  const [industries, setIndustries] = useState<IndustryDto[]>([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!sector) {
      setIndustries([]);
      return;
    }
    setLoading(true);
    api
      .getIndustries(sector)
      .then(setIndustries)
      .catch(() => setIndustries([]))
      .finally(() => setLoading(false));
  }, [sector]);

  const hasAny = value.includes('ANY');

  const toggleAny = () => {
    if (disabled) return;
    // 수정 전: ANY를 켜면 다른 선택을 모두 덮어씀(['ANY']), 끄면 전체 초기화([])
    // 수정 후: ANY만 독립적으로 토글(다른 industry 선택은 유지)
    if (hasAny) onChange(value.filter((v) => v !== 'ANY'));
    else onChange([...value, 'ANY']);
  };

  const toggleIndustry = (name: string) => {
    if (disabled) return;
    // 수정 전: 구체 industry를 선택하면 ANY 자동 해제(value에서 'ANY' 제거)
    // 수정 후: 구체 industry도 독립적으로 토글(ANY 유지 가능)
    if (value.includes(name)) onChange(value.filter((v) => v !== name));
    else onChange([...value, name]);
  };

  if (!sector) {
    return (
      <div style={{ fontSize: '0.9rem', color: 'var(--text-muted)' }}>
        먼저 섹터를 선택하면 해당 섹터의 industry를 고를 수 있습니다.
      </div>
    );
  }

  if (loading) {
    return (
      <div style={{ fontSize: '0.9rem', color: 'var(--text-muted)' }}>
        {sector} 섹터의 industry 목록 로딩 중...
      </div>
    );
  }

  return (
    <div>
      <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 6 }}>Industry 선택 (멀티)</label>
      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
        {/* ANY 옵션 */}
        <button
          type="button"
          onClick={toggleAny}
          disabled={disabled}
          style={{
            padding: '6px 12px',
            borderRadius: 999,
            border: '1px solid var(--border, #ddd)',
            background: hasAny ? 'var(--accent)' : 'var(--surface-hover)',
            color: hasAny ? '#fff' : 'var(--text)',
            fontSize: '0.85rem',
            cursor: disabled ? 'not-allowed' : 'pointer',
            opacity: disabled ? 0.6 : 1,
          }}
        >
          {hasAny ? '✓ ' : ''}
          ANY (섹터 전체)
        </button>

        {industries.map((ind) => {
          const id = ind.value;
          const selected = value.includes(id);
          return (
            <button
              key={id}
              type="button"
              onClick={() => toggleIndustry(id)}
              disabled={disabled}
              style={{
                padding: '6px 12px',
                borderRadius: 999,
                border: '1px solid var(--border, #ddd)',
                background: selected ? 'var(--accent)' : 'var(--surface-hover)',
                color: selected ? '#fff' : 'var(--text)',
                fontSize: '0.85rem',
                cursor: disabled ? 'not-allowed' : 'pointer',
                opacity: disabled ? 0.6 : 1,
              }}
            >
              {selected ? '✓ ' : ''}
              {ind.label}
            </button>
          );
        })}
      </div>
      {hasAny && (
        <p style={{ marginTop: 6, fontSize: '0.8rem', color: 'var(--text-muted)' }}>
          ANY는 이 섹터 전체를 포함합니다. (변경) 이제 ANY와 구체 industry를 동시에 선택할 수 있습니다.
        </p>
      )}
    </div>
  );
}

