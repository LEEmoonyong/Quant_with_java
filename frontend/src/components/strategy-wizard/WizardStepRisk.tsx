import type { RiskManagementDto } from '../../types';

interface WizardStepRiskProps {
  value: RiskManagementDto;
  onChange: (r: RiskManagementDto) => void;
}

export function WizardStepRisk({ value, onChange }: WizardStepRiskProps) {
  const update = (patch: Partial<RiskManagementDto>) => {
    onChange({ ...value, ...patch });
  };

  return (
    <div>
      <h3 style={{ marginTop: 0, marginBottom: '0.75rem', fontSize: '1rem' }}>리스크 관리 설정</h3>
      <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
        손절/익절/트레일링스탑 비율(%)을 설정합니다. 0이면 해당 항목 미사용입니다.
      </p>
      <div style={{ display: 'grid', gap: '1rem', gridTemplateColumns: 'repeat(auto-fill, minmax(200px, 1fr))' }}>
        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>손절 %</label>
          <input
            type="number"
            value={value.stopLossPercent ?? 0}
            onChange={(e) => update({ stopLossPercent: Math.max(0, parseFloat(e.target.value) || 0) })}
            min={0}
            step={0.5}
            style={{ width: '100%' }}
          />
          <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>0이면 미사용</span>
        </div>
        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>익절 %</label>
          <input
            type="number"
            value={value.takeProfitPercent ?? 0}
            onChange={(e) => update({ takeProfitPercent: Math.max(0, parseFloat(e.target.value) || 0) })}
            min={0}
            step={0.5}
            style={{ width: '100%' }}
          />
          <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>0이면 미사용</span>
        </div>
        <div>
          <label style={{ display: 'block', fontSize: '0.85rem', marginBottom: 4 }}>트레일링스탑 %</label>
          <input
            type="number"
            value={value.trailingStopPercent ?? 0}
            onChange={(e) => update({ trailingStopPercent: Math.max(0, parseFloat(e.target.value) || 0) })}
            min={0}
            step={0.5}
            style={{ width: '100%' }}
          />
          <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>0이면 미사용</span>
        </div>
      </div>
    </div>
  );
}
