import type { BacktestResponseDto, StrategyResultDto } from '../types';
import { MetricCard } from './ui/MetricCard';

interface Props {
  result: BacktestResponseDto | StrategyResultDto;
}

/**
 * 백테스트 결과의 주요 메트릭. 값이 변경되면 카운트업 애니메이션이 동작.
 */
export function MetricsCard({ result }: Props) {
  return (
    <div className="grid gap-3 grid-cols-[repeat(auto-fill,minmax(160px,1fr))]">
      <MetricCard
        label="수익률"
        value={result.totalReturn}
        decimals={2}
        suffix="%"
        colorize
      />
      <MetricCard label="승률" value={result.winRate} decimals={1} suffix="%" />
      <MetricCard
        label="최대 낙폭 (MDD)"
        value={result.maxDrawdown}
        decimals={2}
        suffix="%"
        trend="down"
        colorize
      />
      <MetricCard label="샤프 비율" value={result.sharpeRatio} decimals={2} />
      <MetricCard label="거래수" value={result.tradeCount} decimals={0} suffix="회" />
    </div>
  );
}
