import {
  Chart as ChartJS,
  CategoryScale,
  LinearScale,
  BarElement,
  Title,
  Tooltip,
  Legend
} from 'chart.js';
import { Bar } from 'react-chartjs-2';

ChartJS.register(
  CategoryScale,
  LinearScale,
  BarElement,
  Title,
  Tooltip,
  Legend
);

/**
 * MDD(최대 낙폭) 비교 차트
 * @param {{ results: { strategyName: string, maxDrawdown: number }[], title?: string }} props
 */
export function MddChart({ results = [], title = '전략별 최대 낙폭 (MDD)' }) {
  const data = {
    labels: results.map((r) => r.strategyName),
    datasets: [
      {
        label: 'MDD (%)',
        data: results.map((r) => r.maxDrawdown),
        backgroundColor: 'rgba(255, 99, 132, 0.7)',
        borderColor: 'rgb(255, 99, 132)',
        borderWidth: 1
      }
    ]
  };

  const options = {
    responsive: true,
    indexAxis: 'y',
    plugins: {
      legend: { display: false },
      title: { display: true, text: title }
    },
    scales: {
      x: {
        title: { display: true, text: 'MDD (%)' },
        min: 0,
        max: results.length ? Math.max(...results.map((r) => r.maxDrawdown)) * 1.2 || 10 : 10,
        ticks: { callback: (v) => v + '%' }
      }
    }
  };

  return <Bar data={data} options={options} />;
}
