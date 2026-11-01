import type { ReactNode } from 'react';
import { AnimatedNumber } from './AnimatedNumber';

interface Props {
  label: string;
  value: number;
  decimals?: number;
  prefix?: string;
  suffix?: string;
  trend?: 'up' | 'down' | 'neutral';
  /** 값 색상을 변동성에 따라 자동(±)으로 표시 */
  colorize?: boolean;
  icon?: ReactNode;
  /** 작은 보조 라벨 (예: vs 전월) */
  hint?: string;
}

/**
 * 메트릭 표시용 카드. 숫자가 변경되면 카운트업 애니메이션이 동작.
 */
export function MetricCard({
  label, value, decimals = 0, prefix = '', suffix = '',
  trend, colorize, icon, hint,
}: Props) {
  const inferredTrend: 'up' | 'down' | 'neutral' =
    trend ?? (value > 0 ? 'up' : value < 0 ? 'down' : 'neutral');

  const valueColor = colorize
    ? inferredTrend === 'up'
      ? 'text-success'
      : inferredTrend === 'down'
        ? 'text-error'
        : 'text-text'
    : 'text-text';

  return (
    <div className="rounded-xl border border-border bg-surface p-4 hover:border-accent/40 transition-colors">
      <div className="flex items-center justify-between mb-1.5">
        <span className="text-xs text-text-muted">{label}</span>
        {icon && <span className="text-text-muted">{icon}</span>}
      </div>
      <div className={`text-2xl font-semibold font-mono ${valueColor}`}>
        <AnimatedNumber
          value={value}
          decimals={decimals}
          prefix={prefix}
          suffix={suffix}
        />
      </div>
      {hint && <div className="text-xs text-text-muted mt-1">{hint}</div>}
    </div>
  );
}
